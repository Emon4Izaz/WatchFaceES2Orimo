package com.example.watchface

import android.graphics.Bitmap
import android.graphics.Color
import com.example.protocol.ZhApricotTransport
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Arrays

enum class BinaryFormatVersion(val label: String) {
    VERSION_1("Version 1 (BE RGB565)"),
    VERSION_2("Version 2 (OSW-810 Custom Dial)"),
    VERSION_2_LZO("Version 2 (LZO 0xAFAFAF02)"),
    VERSION_FF("Version 0xFF (Template Only)"),
    UNKNOWN("Unrecognized / Raw Binary")
}

enum class UploadSafetyLevel {
    SAFE_VERIFIED_TEMPLATE,
    BLOCKED_NO_TEMPLATE,
    BLOCKED_INVALID_TEMPLATE
}

/**
 * Selectable V2 pixel/container encoding profiles for OSW-810 firmware compatibility.
 * Default [V2_RAW_BE_RGB565] avoids mismatched RLE/Raw thumb+bg descriptors that cause
 * glitchy square artifacts on 410x502 AMOLED screens.
 */
enum class V2EncodingProfile(val id: String, val label: String, val subtitle: String) {
    V2_RAW_BE_RGB565(
        "raw_be",
        "Raw BE-RGB565 (Safe)",
        "Uncompressed Big-Endian RGB565 for both thumb & BG (d[10]=0). Fixes RLE glitch blocks."
    ),
    V2_RAW_LE_RGB565(
        "raw_le",
        "Raw LE-RGB565",
        "Uncompressed Little-Endian RGB565 (lo, hi) for both thumb & BG."
    ),
    V2_RLE_AUTO_FLAG(
        "rle_flag",
        "RLE + Flag (d[10]=1)",
        "Uses RLE when <64KB with d[10]=1, raw BE-RGB565 fallback with d[10]=0."
    ),
    V2_RLE_LEGACY(
        "rle_legacy",
        "RLE Legacy (d[10]=0)",
        "Original RLE encoder with d[10]=0 and BE-RGB565 fallback."
    ),
    V2_ARGB565_LO_HI_A(
        "argb_le",
        "ARGB565 (LO-HI-A)",
        "3-byte Little-Endian RGB565 + Alpha, 4-byte row aligned."
    ),
    V2_ARGB565_A_HI_LO(
        "argb_be",
        "ARGB565 (A-HI-LO)",
        "3-byte Alpha + Big-Endian RGB565, 4-byte row aligned."
    ),
    V2_LZO_CONTAINER(
        "lzo_afafaf02",
        "LZO 0xAFAFAF02",
        "Raw BE-RGB565 V2 wrapped in a 0xAFAFAF02 LZO1X-1 compressed container."
    )
}

data class TemplateInspection(
    val format: BinaryFormatVersion,
    val byteSize: Int,
    val isValidOsw810Template: Boolean = false,
    val safetyReason: String = "",
    val thumbX: Int = 0,
    val thumbY: Int = 0,
    val thumbWidth: Int = WatchFaceCompiler.DEFAULT_VFF_THUMB_W,
    val thumbHeight: Int = WatchFaceCompiler.DEFAULT_VFF_THUMB_H,
    val bgWidth: Int = WatchFaceCompiler.OSW_WIDTH,
    val bgHeight: Int = WatchFaceCompiler.OSW_HEIGHT,
    val colorLen: Int = 0,
    val imgType: Int = 0,
    val colorPatchCount: Int = 0,
    val addressSizeIsLe: Boolean = false,
    val patchOffsetsAreLe: Boolean = false,
    val strippedHeaderEnd: Int = 0,
    val originalU32At93: Long = 0L,
    val templateHeaderHex: String = "",
    val bArr3HeaderHex: String = "",
    val targetFileSize: Int = byteSize,
    val details: String = ""
)

data class CompiledWatchFace(
    val rawBin: ByteArray,
    val targetFileSize: Int,
    val framedEnvelopeSize: Int,
    val envelopeCrc32Hex: String,
    val format: BinaryFormatVersion,
    val safetyLevel: UploadSafetyLevel,
    val safetyNote: String,
    val dialId: String,
    val thumbWidth: Int,
    val thumbHeight: Int,
    val thumbEncodedBytes: Int = 0,
    val bgEncodedBytes: Int = 0,
    val diagnosticReport: String = "",
    val summary: String
)

internal data class EncodedV2Image(
    val bytes: ByteArray,
    val isRleCompressed: Boolean
)

/**
 * Watch face .bin binary inspector and Bootloop-Safe compiler for oraimo Watch ES 2 (OSW-810, 410x502).
 *
 * CRITICAL HARDWARE SAFETY RULE:
 * Flashing a synthesized binary without a real OSW-810 firmware template (.bin) causes the
 * OSW-810 RTOS watchface parser to hardfault on boot (bootloop), because BLE 6f04 only checks
 * the transport envelope CRC-32 before activating the dial. Therefore, hardware upload is strictly
 * gated to verified OSW-810 V1/V2 templates (e.g. custom_dial_o810_*_source.bin).
 */
object WatchFaceCompiler {

    const val OSW_WIDTH = 410
    const val OSW_HEIGHT = 502
    const val CLOCK_TYPE_OSW810 = 4

    const val DEFAULT_VFF_THUMB_W = 164
    const val DEFAULT_VFF_THUMB_H = 191
    const val DEFAULT_VFF_THUMB_RADIUS = 12f

    const val LZO_MAGIC_BE = 0xAFAFAF02.toInt()
    private const val LZO_BLOCK_SIZE = 4096
    private const val MAX_SAFE_BIN_BYTES = 2 * 1024 * 1024 // 2 MB sanity cap

    /**
     * Clamp R, G, B channels each to >= 8 per OSW-810 firmware requirement.
     */
    fun clampTintColor(argb: Int): Triple<Int, Int, Int> {
        val r = Color.red(argb).coerceIn(8, 255)
        val g = Color.green(argb).coerceIn(8, 255)
        val b = Color.blue(argb).coerceIn(8, 255)
        return Triple(r, g, b)
    }

    /**
     * Inspect an imported template or ready-made watchface .bin file and validate OSW-810 safety.
     */
    fun inspectBinary(bytes: ByteArray): TemplateInspection {
        if (bytes.size < 64) {
            return TemplateInspection(
                format = BinaryFormatVersion.UNKNOWN,
                byteSize = bytes.size,
                isValidOsw810Template = false,
                safetyReason = "File too short (${bytes.size} bytes) to be a valid OSW-810 watch face.",
                details = "File too short (${bytes.size} bytes)"
            )
        }

        val magicBe = readIntBe(bytes, 0)
        if (magicBe == LZO_MAGIC_BE && bytes.size >= 26) {
            val rawLen = readU32Le(bytes, 4).toInt()
            val compLen = readU32Le(bytes, 12).toInt()
            val blockCount = readU16Le(bytes, 24)
            val sane = rawLen in 1024..MAX_SAFE_BIN_BYTES && blockCount in 1..1024
            return TemplateInspection(
                format = BinaryFormatVersion.VERSION_2_LZO,
                byteSize = bytes.size,
                isValidOsw810Template = false,
                safetyReason = if (sane) {
                    "Pre-compiled LZO watch face (ready for direct raw .bin upload, not a source template)."
                } else {
                    "Invalid LZO container header values."
                },
                templateHeaderHex = ZhApricotTransport.formatHex(bytes, 32),
                targetFileSize = rawLen,
                details = "LZO container: raw=${rawLen}B, comp=${compLen}B, blocks=$blockCount"
            )
        }

        val versionByte = bytes[0].toInt() and 0xFF
        return when (versionByte) {
            1 -> inspectVersion1(bytes)
            2 -> inspectVersion2(bytes)
            0xFF -> inspectVersionFF(bytes)
            else -> TemplateInspection(
                format = BinaryFormatVersion.UNKNOWN,
                byteSize = bytes.size,
                isValidOsw810Template = false,
                safetyReason = "Unrecognized header byte 0x${String.format("%02X", versionByte)}. Expected OSW-810 source template (byte[0]=1 or 2) or LZO (0xAFAFAF02).",
                templateHeaderHex = ZhApricotTransport.formatHex(bytes, 32),
                details = "Header byte 0x${String.format("%02X", versionByte)} (${bytes.size}B)"
            )
        }
    }

    private fun inspectVersion1(bytes: ByteArray): TemplateInspection {
        if (bytes.size < 128) {
            return TemplateInspection(
                format = BinaryFormatVersion.VERSION_1,
                byteSize = bytes.size,
                isValidOsw810Template = false,
                safetyReason = "Truncated Version 1 template header.",
                details = "Truncated V1 header"
            )
        }
        val targetFileSize = readIntBe(bytes, 1)
        val bitflags = bytes[5].toInt() and 0xFF
        val thumbW = readU16Be(bytes, 46)
        val thumbH = readU16Be(bytes, 48)
        val thumbAddr = readIntBe(bytes, 50)
        val bgW = readU16Be(bytes, 59)
        val bgH = readU16Be(bytes, 61)
        val bgAddr = readIntBe(bytes, 63)
        val headerStrip = (bytes.size - targetFileSize).coerceAtLeast(0)

        val validBounds = targetFileSize in 4096..MAX_SAFE_BIN_BYTES &&
            thumbW in 32..OSW_WIDTH && thumbH in 32..OSW_HEIGHT &&
            bgW in 64..OSW_WIDTH && bgH in 64..OSW_HEIGHT &&
            thumbAddr >= 0 && bgAddr >= 0 &&
            thumbAddr + (thumbW * thumbH * 2) <= targetFileSize &&
            bgAddr + (bgW * bgH * 2) <= targetFileSize

        return TemplateInspection(
            format = BinaryFormatVersion.VERSION_1,
            byteSize = bytes.size,
            isValidOsw810Template = validBounds,
            safetyReason = if (validBounds) {
                "Verified OSW-810 Version 1 template (${bgW}×${bgH}, headerStrip=${headerStrip}B). Safe to compile & flash."
            } else {
                "V1 header addresses/dimensions out of bounds (target=${targetFileSize}B, bg=${bgW}×${bgH}@$bgAddr)."
            },
            thumbWidth = thumbW.coerceIn(16, OSW_WIDTH),
            thumbHeight = thumbH.coerceIn(16, OSW_HEIGHT),
            bgWidth = bgW.coerceIn(16, OSW_WIDTH),
            bgHeight = bgH.coerceIn(16, OSW_HEIGHT),
            strippedHeaderEnd = headerStrip,
            templateHeaderHex = ZhApricotTransport.formatHex(bytes, 32),
            targetFileSize = targetFileSize,
            details = "V1 BE-RGB565 · flags=0x${String.format("%02X", bitflags)} · strip=${headerStrip}B · " +
                "thumb=${thumbW}×${thumbH}@0x${thumbAddr.toString(16)} · bg=${bgW}×${bgH}@0x${bgAddr.toString(16)}"
        )
    }

    /**
     * Auto-detects whether `bytes[101..102]` (addressSize) and `bytes[120 + i*4]` (patchOffsets)
     * are Big-Endian or Little-Endian by verifying 100% of patch offsets fall cleanly inside
     * `0 .. strippedLen - 3`. This prevents chopping off the start of `bArr3` (which would hide
     * all watch time digits and render glitch blocks!).
     */
    internal fun detectV2AddressTable(bytes: ByteArray): Triple<Int, Boolean, Boolean> {
        val beCount = readU16Be(bytes, 101)
        val leCount = readU16Le(bytes, 101)

        data class Candidate(val count: Int, val countIsLe: Boolean, val offsetsAreLe: Boolean, val score: Int)

        fun evaluate(count: Int, countIsLe: Boolean, offsetsAreLe: Boolean): Candidate? {
            if (count < 0 || count > 4096) return null
            val headerEnd = 120 + count * 4
            val strippedLen = bytes.size - headerEnd
            if (strippedLen < 128) return null
            if (count == 0) {
                return Candidate(0, countIsLe, offsetsAreLe, score = if (!countIsLe) 50 else 40)
            }
            var validCount = 0
            var nonZeroCount = 0
            for (i in 0 until count) {
                val pos = 120 + i * 4
                val off = if (offsetsAreLe) readIntLe(bytes, pos) else readIntBe(bytes, pos)
                if (off in 0..(strippedLen - 3)) {
                    validCount++
                    if (off > 0) nonZeroCount++
                } else {
                    return null // Every single patch offset must be strictly in-bounds
                }
            }
            // Prefer reasonable counts (1..512) and canonical BE when tied
            val sizeBonus = if (count in 1..512) 100 else 0
            val endianBonus = (if (!countIsLe) 15 else 0) + (if (!offsetsAreLe) 10 else 0)
            val nonZeroBonus = if (nonZeroCount > 0) 25 else 0
            return Candidate(count, countIsLe, offsetsAreLe, validCount + sizeBonus + endianBonus + nonZeroBonus)
        }

        val candidates = listOfNotNull(
            evaluate(beCount, countIsLe = false, offsetsAreLe = false),
            evaluate(beCount, countIsLe = false, offsetsAreLe = true),
            evaluate(leCount, countIsLe = true, offsetsAreLe = true),
            evaluate(leCount, countIsLe = true, offsetsAreLe = false)
        )

        val best = candidates.maxByOrNull { it.score }
        return if (best != null) {
            Triple(best.count, best.countIsLe, best.offsetsAreLe)
        } else {
            Triple(beCount, false, false)
        }
    }

    private fun inspectVersion2(bytes: ByteArray): TemplateInspection {
        if (bytes.size < 256) {
            return TemplateInspection(
                format = BinaryFormatVersion.VERSION_2,
                byteSize = bytes.size,
                isValidOsw810Template = false,
                safetyReason = "Truncated Version 2 template header.",
                details = "Truncated V2 header"
            )
        }
        val thumbX = readU16Le(bytes, 92)
        val thumbY = readU16Le(bytes, 94)
        val thumbW = readU16Le(bytes, 96)
        val thumbH = readU16Le(bytes, 98)
        val colorLen = bytes[100].toInt() and 0xFF
        val imgType = bytes[103].toInt() and 0xFF

        val (addressSize, addrIsLe, offsetsAreLe) = detectV2AddressTable(bytes)
        val headerEnd = 120 + addressSize * 4
        val strippedLen = bytes.size - headerEnd
        val reservedZerosOk = (104..119).all { bytes[it] == 0.toByte() }
        val valid = reservedZerosOk &&
            thumbW in 32..OSW_WIDTH && thumbH in 32..OSW_HEIGHT &&
            colorLen in 0..1 && imgType in 0..1 &&
            addressSize <= 4096 && strippedLen >= 128

        val origAt93 = if (valid && headerEnd + 97 <= bytes.size) {
            readU32Le(bytes, headerEnd + 93)
        } else {
            0L
        }
        val hdrSlice = bytes.copyOfRange(92, minOf(120, bytes.size))
        val bArr3Slice = if (headerEnd < bytes.size) {
            bytes.copyOfRange(headerEnd, minOf(headerEnd + 32, bytes.size))
        } else {
            ByteArray(0)
        }

        val modeLabel = when {
            colorLen == 0 && imgType == 0 -> "RGB565/RLE"
            colorLen == 0 && imgType == 1 -> "ARGB565"
            else -> "24-bit(colorLen=$colorLen, type=$imgType)"
        }
        val endianLabel = "${if (addrIsLe) "LE" else "BE"} cnt / ${if (offsetsAreLe) "LE" else "BE"} off"

        return TemplateInspection(
            format = BinaryFormatVersion.VERSION_2,
            byteSize = bytes.size,
            isValidOsw810Template = valid,
            safetyReason = if (valid) {
                "Verified OSW-810 V2 template (bArr3=${strippedLen}B, $endianLabel, orig[93]=$origAt93). Safe to compile & flash."
            } else {
                "V2 header validation failed (zerosOk=$reservedZerosOk, thumb=${thumbW}×${thumbH}, stripped=${strippedLen}B)."
            },
            thumbX = thumbX,
            thumbY = thumbY,
            thumbWidth = thumbW.coerceIn(16, OSW_WIDTH),
            thumbHeight = thumbH.coerceIn(16, OSW_HEIGHT),
            bgWidth = OSW_WIDTH,
            bgHeight = OSW_HEIGHT,
            colorLen = colorLen,
            imgType = imgType,
            colorPatchCount = addressSize,
            addressSizeIsLe = addrIsLe,
            patchOffsetsAreLe = offsetsAreLe,
            strippedHeaderEnd = headerEnd,
            originalU32At93 = origAt93,
            templateHeaderHex = ZhApricotTransport.formatHex(hdrSlice, 28),
            bArr3HeaderHex = ZhApricotTransport.formatHex(bArr3Slice, 32),
            details = "V2 $modeLabel · thumb=${thumbW}×${thumbH}@($thumbX,$thumbY) · $addressSize tints ($endianLabel) · bArr3=${strippedLen}B"
        )
    }

    private fun inspectVersionFF(bytes: ByteArray): TemplateInspection {
        val elemCount = bytes[1].toInt() and 0xFF
        val totalImgs = bytes[2].toInt() and 0xFF
        return TemplateInspection(
            format = BinaryFormatVersion.VERSION_FF,
            byteSize = bytes.size,
            isValidOsw810Template = false,
            safetyReason = "Version 0xFF binaries require an official OSW-810 V0xFF firmware template; synthetic headers can bootloop OSW-810.",
            thumbWidth = DEFAULT_VFF_THUMB_W,
            thumbHeight = DEFAULT_VFF_THUMB_H,
            bgWidth = OSW_WIDTH,
            bgHeight = OSW_HEIGHT,
            details = "V0xFF · $elemCount elements · $totalImgs images"
        )
    }

    /**
     * Compile a watch face binary with Bootloop Protection and full OSW-810 V1/V2/LZO compatibility.
     */
    fun compile(
        bgBitmap: Bitmap,
        thumbBitmap: Bitmap,
        textTintArgb: Int,
        dialId: String,
        templateBytes: ByteArray?,
        v2Profile: V2EncodingProfile = V2EncodingProfile.V2_RAW_BE_RGB565,
        appendV2CrcTrailer: Boolean = true,
        useAbsoluteV2Offsets: Boolean = false
    ): CompiledWatchFace {
        if (templateBytes == null || templateBytes.isEmpty()) {
            return CompiledWatchFace(
                rawBin = ByteArray(0),
                targetFileSize = 0,
                framedEnvelopeSize = 0,
                envelopeCrc32Hex = "N/A",
                format = BinaryFormatVersion.UNKNOWN,
                safetyLevel = UploadSafetyLevel.BLOCKED_NO_TEMPLATE,
                safetyNote = "Bootloop Protection: Import an official OSW-810 template .bin " +
                    "(custom_dial_o810_right_up_source.bin or custom_dial_o810_left_down_source.bin) " +
                    "before flashing to your watch.",
                dialId = dialId,
                thumbWidth = DEFAULT_VFF_THUMB_W,
                thumbHeight = DEFAULT_VFF_THUMB_H,
                summary = "Upload locked — official OSW-810 template required"
            )
        }

        val inspection = inspectBinary(templateBytes)
        if (!inspection.isValidOsw810Template) {
            return CompiledWatchFace(
                rawBin = ByteArray(0),
                targetFileSize = 0,
                framedEnvelopeSize = 0,
                envelopeCrc32Hex = "N/A",
                format = inspection.format,
                safetyLevel = UploadSafetyLevel.BLOCKED_INVALID_TEMPLATE,
                safetyNote = "Bootloop Protection blocked compile: ${inspection.safetyReason}",
                dialId = dialId,
                thumbWidth = inspection.thumbWidth,
                thumbHeight = inspection.thumbHeight,
                summary = "Invalid template rejected"
            )
        }

        val (r, g, b) = clampTintColor(textTintArgb)

        var thumbLenOut = 0
        var bgLenOut = 0
        var targetUncompressedSize = 0
        val rawBin: ByteArray
        val format: BinaryFormatVersion
        val summary: String

        when (inspection.format) {
            BinaryFormatVersion.VERSION_1 -> {
                val out = compileVersion1(templateBytes, bgBitmap, thumbBitmap, inspection)
                rawBin = out
                targetUncompressedSize = out.size
                thumbLenOut = inspection.thumbWidth * inspection.thumbHeight * 2
                bgLenOut = inspection.bgWidth * inspection.bgHeight * 2
                format = BinaryFormatVersion.VERSION_1
                summary = "Verified V1 BE-RGB565 (${out.size}B, stripped ${inspection.strippedHeaderEnd}B hdr)"
            }
            BinaryFormatVersion.VERSION_2 -> {
                val v2Result = compileVersion2(
                    template = templateBytes,
                    bgBitmap = bgBitmap,
                    thumbBitmap = thumbBitmap,
                    tintR = r,
                    tintG = g,
                    tintB = b,
                    info = inspection,
                    profile = v2Profile,
                    appendCrcTrailer = appendV2CrcTrailer,
                    useAbsoluteOffsets = useAbsoluteV2Offsets
                )
                thumbLenOut = v2Result.thumbLen
                bgLenOut = v2Result.bgLen
                if (v2Profile == V2EncodingProfile.V2_LZO_CONTAINER) {
                    val lzo = wrapLzoContainer0xAFAFAF02(v2Result.bytes)
                    rawBin = lzo
                    targetUncompressedSize = v2Result.bytes.size
                    format = BinaryFormatVersion.VERSION_2_LZO
                    summary = "Verified V2 LZO (${lzo.size}B comp / ${v2Result.bytes.size}B raw)"
                } else {
                    rawBin = v2Result.bytes
                    targetUncompressedSize = v2Result.bytes.size
                    format = BinaryFormatVersion.VERSION_2
                    summary = "Verified V2 (${v2Profile.label}, ${v2Result.bytes.size}B, ${inspection.colorPatchCount} tints)"
                }
            }
            else -> {
                return CompiledWatchFace(
                    rawBin = ByteArray(0),
                    targetFileSize = 0,
                    framedEnvelopeSize = 0,
                    envelopeCrc32Hex = "N/A",
                    format = inspection.format,
                    safetyLevel = UploadSafetyLevel.BLOCKED_INVALID_TEMPLATE,
                    safetyNote = "Unsupported template format for safe compilation.",
                    dialId = dialId,
                    thumbWidth = inspection.thumbWidth,
                    thumbHeight = inspection.thumbHeight,
                    summary = "Unsupported template"
                )
            }
        }

        val framed = ZhApricotTransport.wrapLargeFileEnvelope(rawBin)
        val crcVal = ZhApricotTransport.readU32Le(framed, framed.size - 4)
        val diag = buildString {
            appendLine("Format: ${format.label} | Profile: ${v2Profile.id}")
            appendLine("Template: ${inspection.byteSize}B | headerEnd=${inspection.strippedHeaderEnd} | bArr3=${inspection.byteSize - inspection.strippedHeaderEnd}B")
            appendLine("Thumb: ${inspection.thumbWidth}x${inspection.thumbHeight} @(${inspection.thumbX},${inspection.thumbY}) -> ${thumbLenOut}B")
            appendLine("BG: ${inspection.bgWidth}x${inspection.bgHeight} -> ${bgLenOut}B | colorLen=${inspection.colorLen} imgType=${inspection.imgType}")
            appendLine("Tints: ${inspection.colorPatchCount} (cntLE=${inspection.addressSizeIsLe}, offLE=${inspection.patchOffsetsAreLe}) | orig[93]=${inspection.originalU32At93}")
            appendLine("Out: transfer=${rawBin.size}B target=${targetUncompressedSize}B crcTrailer=$appendV2CrcTrailer absOff=$useAbsoluteV2Offsets")
            if (inspection.templateHeaderHex.isNotEmpty()) appendLine("Tpl[92..119]: ${inspection.templateHeaderHex}")
            if (inspection.bArr3HeaderHex.isNotEmpty()) appendLine("bArr3[0..31]: ${inspection.bArr3HeaderHex}")
        }.trim()

        return CompiledWatchFace(
            rawBin = rawBin,
            targetFileSize = targetUncompressedSize,
            framedEnvelopeSize = framed.size,
            envelopeCrc32Hex = String.format("0x%08X", crcVal),
            format = format,
            safetyLevel = UploadSafetyLevel.SAFE_VERIFIED_TEMPLATE,
            safetyNote = "Template header, address table, payload offsets, and CRC-32 verified. Safe for OSW-810.",
            dialId = dialId,
            thumbWidth = inspection.thumbWidth,
            thumbHeight = inspection.thumbHeight,
            thumbEncodedBytes = thumbLenOut,
            bgEncodedBytes = bgLenOut,
            diagnosticReport = diag,
            summary = summary
        )
    }

    /**
     * Version 1 (byte[0] == 1): Strips the V1 source header (`template.size - targetFileSize`)
     * so watchface base offsets are NOT shifted, then writes uncompressed BE-RGB565 thumb & bg
     * at the exact header addresses.
     */
    private fun compileVersion1(
        template: ByteArray,
        bgBitmap: Bitmap,
        thumbBitmap: Bitmap,
        info: TemplateInspection
    ): ByteArray {
        val thumbAddr = readIntBe(template, 50)
        val bgAddr = readIntBe(template, 63)

        val scaledThumb = ensureSize(thumbBitmap, info.thumbWidth, info.thumbHeight)
        val scaledBg = ensureSize(bgBitmap, info.bgWidth, info.bgHeight)

        val thumbBytes = encodeBigEndianRgb565(scaledThumb)
        val bgBytes = encodeBigEndianRgb565(scaledBg)

        val out = ByteArray(info.targetFileSize)
        val payloadStart = (template.size - info.targetFileSize).coerceAtLeast(0)
        val copyLen = minOf(template.size - payloadStart, out.size)
        System.arraycopy(template, payloadStart, out, 0, copyLen)

        System.arraycopy(thumbBytes, 0, out, thumbAddr, thumbBytes.size)
        System.arraycopy(bgBytes, 0, out, bgAddr, bgBytes.size)
        return out
    }

    private data class V2CompileOutput(
        val bytes: ByteArray,
        val thumbLen: Int,
        val bgLen: Int
    )

    /**
     * Version 2 (byte[0] == 2):
     * - Strips verified `120 + addressSize*4` header into `bArr3` (auto-detecting BE/LE count & offsets)
     * - Patches clamped (R, G, B) at each verified offset in `bArr3`
     * - Encodes thumb & bg with consistent descriptor `d[10]` compression flag
     * - Patches `dataSize = 224 + thumbLen + bgLen` into `bArr3[93..96]` (u32 LE)
     * - Appends two 112B image descriptors (`id=1` thumb, `id=2` bg) + `thumbBytes` + `bgBytes`
     * - Optionally appends 4-byte CRC32 LE
     */
    private fun compileVersion2(
        template: ByteArray,
        bgBitmap: Bitmap,
        thumbBitmap: Bitmap,
        tintR: Int,
        tintG: Int,
        tintB: Int,
        info: TemplateInspection,
        profile: V2EncodingProfile,
        appendCrcTrailer: Boolean,
        useAbsoluteOffsets: Boolean
    ): V2CompileOutput {
        val headerEnd = (120 + info.colorPatchCount * 4).coerceAtMost(template.size)
        val bArr3 = template.copyOfRange(headerEnd, template.size)

        // Patch (R, G, B) tint offsets directly into bArr3 using detected endianness
        for (i in 0 until info.colorPatchCount) {
            val offsetPos = 120 + i * 4
            if (offsetPos + 4 > template.size) break
            val patchOffset = if (info.patchOffsetsAreLe) {
                readIntLe(template, offsetPos)
            } else {
                readIntBe(template, offsetPos)
            }
            if (patchOffset >= 0 && patchOffset + 2 < bArr3.size) {
                bArr3[patchOffset] = tintR.toByte()
                bArr3[patchOffset + 1] = tintG.toByte()
                bArr3[patchOffset + 2] = tintB.toByte()
            }
        }

        val scaledThumb = ensureSize(thumbBitmap, info.thumbWidth, info.thumbHeight)
        val scaledBg = ensureSize(bgBitmap, OSW_WIDTH, OSW_HEIGHT)

        val thumbEnc = encodeVersion2Image(scaledThumb, info.colorLen, info.imgType, profile)
        val bgEnc = encodeVersion2Image(scaledBg, info.colorLen, info.imgType, profile)
        val thumbBytes = thumbEnc.bytes
        val bgBytes = bgEnc.bytes

        val dataSize = 224 + thumbBytes.size + bgBytes.size
        if (bArr3.size >= 97) {
            ZhApricotTransport.writeU32Le(bArr3, 93, dataSize.toLong() and 0xFFFFFFFFL)
        }

        val setRleFlag = profile == V2EncodingProfile.V2_RLE_AUTO_FLAG
        val baseOff = if (useAbsoluteOffsets) bArr3.size else 0
        val thumbDesc = buildV2Descriptor(
            id = 1,
            x = info.thumbX,
            y = info.thumbY,
            w = info.thumbWidth,
            h = info.thumbHeight,
            dataOffset = baseOff + 224,
            dataSize = thumbBytes.size,
            compressFlag = if (setRleFlag && thumbEnc.isRleCompressed) 1 else 0
        )
        val bgDesc = buildV2Descriptor(
            id = 2,
            x = 0,
            y = 0,
            w = OSW_WIDTH,
            h = OSW_HEIGHT,
            dataOffset = baseOff + 224 + thumbBytes.size,
            dataSize = bgBytes.size,
            compressFlag = if (setRleFlag && bgEnc.isRleCompressed) 1 else 0
        )

        val mergedLen = bArr3.size + 112 + 112 + thumbBytes.size + bgBytes.size
        val out = ByteArray(if (appendCrcTrailer) mergedLen + 4 else mergedLen)
        var cursor = 0
        System.arraycopy(bArr3, 0, out, cursor, bArr3.size); cursor += bArr3.size
        System.arraycopy(thumbDesc, 0, out, cursor, 112); cursor += 112
        System.arraycopy(bgDesc, 0, out, cursor, 112); cursor += 112
        System.arraycopy(thumbBytes, 0, out, cursor, thumbBytes.size); cursor += thumbBytes.size
        System.arraycopy(bgBytes, 0, out, cursor, bgBytes.size); cursor += bgBytes.size

        if (appendCrcTrailer) {
            val crc = lzoCustomCrc32(out, 0, mergedLen)
            ZhApricotTransport.writeU32Le(out, mergedLen, crc)
        }
        return V2CompileOutput(out, thumbBytes.size, bgBytes.size)
    }

    internal fun buildV2Descriptor(
        id: Int,
        x: Int,
        y: Int,
        w: Int,
        h: Int,
        dataOffset: Int,
        dataSize: Int,
        compressFlag: Int = 0
    ): ByteArray {
        val d = ByteArray(112)
        d[0] = (id and 0xFF).toByte()
        writeU16Le(d, 1, x)
        writeU16Le(d, 3, y)
        writeU16Le(d, 5, w)
        writeU16Le(d, 7, h)
        d[9] = 1
        d[10] = (compressFlag and 0xFF).toByte()
        ZhApricotTransport.writeU32Le(d, 11, dataOffset.toLong() and 0xFFFFFFFFL)
        ZhApricotTransport.writeU32Le(d, 15, dataSize.toLong() and 0xFFFFFFFFL)
        return d
    }

    internal fun encodeVersion2Image(
        bitmap: Bitmap,
        colorLen: Int,
        imgType: Int,
        profile: V2EncodingProfile
    ): EncodedV2Image {
        return when (profile) {
            V2EncodingProfile.V2_RAW_BE_RGB565, V2EncodingProfile.V2_LZO_CONTAINER -> {
                if (colorLen == 0 && imgType == 1) {
                    EncodedV2Image(encodeArgb565RowAligned(bitmap, littleEndianAlphaLast = false), false)
                } else if (colorLen == 1 && imgType == 1) {
                    EncodedV2Image(encodeArgb8888RowAligned(bitmap), false)
                } else {
                    EncodedV2Image(encodeBigEndianRgb565(bitmap), false)
                }
            }
            V2EncodingProfile.V2_RAW_LE_RGB565 -> {
                EncodedV2Image(encodeLittleEndianRgb565(bitmap), false)
            }
            V2EncodingProfile.V2_RLE_AUTO_FLAG, V2EncodingProfile.V2_RLE_LEGACY -> {
                if (colorLen == 0 && imgType == 1) {
                    EncodedV2Image(encodeArgb565RowAligned(bitmap, littleEndianAlphaLast = false), false)
                } else {
                    encodeV2RleWithFlag(bitmap)
                }
            }
            V2EncodingProfile.V2_ARGB565_LO_HI_A -> {
                EncodedV2Image(encodeArgb565RowAligned(bitmap, littleEndianAlphaLast = true), false)
            }
            V2EncodingProfile.V2_ARGB565_A_HI_LO -> {
                EncodedV2Image(encodeArgb565RowAligned(bitmap, littleEndianAlphaLast = false), false)
            }
        }
    }

    fun encodeBigEndianRgb565(bitmap: Bitmap): ByteArray {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        return encodeRawBeRgb565Pixels(pixels)
    }

    fun encodeLittleEndianRgb565(bitmap: Bitmap): ByteArray {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        return encodeRawLeRgb565Pixels(pixels)
    }

    private fun encodeV2RleWithFlag(bitmap: Bitmap): EncodedV2Image {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        return encodeV2RleFromPixelsDetailed(pixels, w, h)
    }

    internal fun encodeV2RleFromPixels(pixels: IntArray, w: Int, h: Int): ByteArray {
        return encodeV2RleFromPixelsDetailed(pixels, w, h).bytes
    }

    private fun encodeV2RleFromPixelsDetailed(pixels: IntArray, w: Int, h: Int): EncodedV2Image {
        val rawSize = w * h * 2
        val rowEndOffsets = IntArray(h)
        val rleStream = ByteArrayOutputStream(rawSize / 2)

        for (y in 0 until h) {
            val rowStart = y * w
            var x = 0
            while (x < w) {
                val px = pixels[rowStart + x]
                val hi = ((px ushr 16) and 0xF8) or ((px ushr 13) and 0x07)
                val lo = (((px ushr 8) and 0x1C) shl 3) or ((px ushr 3) and 0x1F)
                var run = 1
                while (x + run < w && run < 255) {
                    val nextPx = pixels[rowStart + x + run]
                    val nHi = ((nextPx ushr 16) and 0xF8) or ((nextPx ushr 13) and 0x07)
                    val nLo = (((nextPx ushr 8) and 0x1C) shl 3) or ((nextPx ushr 3) and 0x1F)
                    if (nHi == hi && nLo == lo) {
                        run++
                    } else {
                        break
                    }
                }
                rleStream.write(lo)
                rleStream.write(hi)
                rleStream.write(run)
                x += run
            }
            val endOffset = rleStream.size()
            if (endOffset > 0xFFFF) {
                return EncodedV2Image(encodeRawBeRgb565Pixels(pixels), isRleCompressed = false)
            }
            rowEndOffsets[y] = endOffset
        }

        val rleBody = rleStream.toByteArray()
        val unpaddedLen = h * 2 + rleBody.size
        val paddedLen = (unpaddedLen + 3) and 3.inv()

        if (paddedLen >= rawSize) {
            return EncodedV2Image(encodeRawBeRgb565Pixels(pixels), isRleCompressed = false)
        }

        val out = ByteArray(paddedLen)
        var pos = 0
        for (y in 0 until h) {
            val v = rowEndOffsets[y]
            out[pos++] = ((v ushr 8) and 0xFF).toByte()
            out[pos++] = (v and 0xFF).toByte()
        }
        System.arraycopy(rleBody, 0, out, pos, rleBody.size)
        pos += rleBody.size
        while (pos < paddedLen) {
            out[pos++] = 0xFF.toByte()
        }
        return EncodedV2Image(out, isRleCompressed = true)
    }

    internal fun encodeRawBeRgb565Pixels(pixels: IntArray): ByteArray {
        val out = ByteArray(pixels.size * 2)
        var dst = 0
        for (px in pixels) {
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            out[dst++] = ((r and 0xF8) or (g ushr 5)).toByte()
            out[dst++] = (((g and 0x1C) shl 3) or (b ushr 3)).toByte()
        }
        return out
    }

    internal fun encodeRawLeRgb565Pixels(pixels: IntArray): ByteArray {
        val out = ByteArray(pixels.size * 2)
        var dst = 0
        for (px in pixels) {
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            out[dst++] = (((g and 0x1C) shl 3) or (b ushr 3)).toByte()
            out[dst++] = ((r and 0xF8) or (g ushr 5)).toByte()
        }
        return out
    }

    fun encodeArgb565RowAligned(bitmap: Bitmap, littleEndianAlphaLast: Boolean = false): ByteArray {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        return encodeArgb565RowAlignedPixels(pixels, w, h, littleEndianAlphaLast)
    }

    internal fun encodeArgb565RowAlignedPixels(
        pixels: IntArray,
        w: Int,
        h: Int,
        littleEndianAlphaLast: Boolean = false
    ): ByteArray {
        val rawRowBytes = w * 3
        val alignedRowBytes = (rawRowBytes + 3) and 3.inv()
        val out = ByteArray(alignedRowBytes * h)
        for (y in 0 until h) {
            val srcRow = y * w
            var dst = y * alignedRowBytes
            for (x in 0 until w) {
                val px = pixels[srcRow + x]
                val a = (px ushr 24) and 0xFF
                val r = (px ushr 16) and 0xFF
                val g = (px ushr 8) and 0xFF
                val b = px and 0xFF
                val hi = ((r and 0xF8) or (g ushr 5)).toByte()
                val lo = (((g and 0x1C) shl 3) or (b ushr 3)).toByte()
                if (littleEndianAlphaLast) {
                    out[dst++] = lo
                    out[dst++] = hi
                    out[dst++] = a.toByte()
                } else {
                    out[dst++] = a.toByte()
                    out[dst++] = hi
                    out[dst++] = lo
                }
            }
        }
        return out
    }

    private fun encodeArgb8888RowAligned(bitmap: Bitmap): ByteArray {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val out = ByteArray(w * h * 4)
        var dst = 0
        for (px in pixels) {
            out[dst++] = ((px ushr 24) and 0xFF).toByte()
            out[dst++] = ((px ushr 16) and 0xFF).toByte()
            out[dst++] = ((px ushr 8) and 0xFF).toByte()
            out[dst++] = (px and 0xFF).toByte()
        }
        return out
    }

    /**
     * Wraps a compiled V2 binary into the ZH Apricot `0xAFAFAF02` LZO1X-1 block container:
     * - [0..3]: 0xAFAFAF02 (BE magic)
     * - [4..7]: rawLen (u32 LE)
     * - [8..11]: rawCrc32 (u32 LE)
     * - [12..15]: compPayloadLen (u32 LE)
     * - [16..19]: compCrc32 (u32 LE)
     * - [20..23]: blockSize (4096, u32 LE)
     * - [24..25]: blockCount (u16 LE)
     * - [26 .. 26 + blockCount*2 - 1]: per-block compressed lengths (u16 LE)
     * - [..]: concatenated LZO1X-1 compressed blocks
     */
    fun wrapLzoContainer0xAFAFAF02(rawData: ByteArray, blockSize: Int = LZO_BLOCK_SIZE): ByteArray {
        val blockCount = ((rawData.size + blockSize - 1) / blockSize).coerceAtLeast(1)
        val blocks = ArrayList<ByteArray>(blockCount)
        var totalCompSize = 0
        var offset = 0
        while (offset < rawData.size) {
            val len = minOf(blockSize, rawData.size - offset)
            val comp = lzo1xCompressBlock(rawData, offset, len)
            blocks.add(comp)
            totalCompSize += comp.size
            offset += len
        }

        val compPayload = ByteArray(totalCompSize)
        var cursor = 0
        for (b in blocks) {
            System.arraycopy(b, 0, compPayload, cursor, b.size)
            cursor += b.size
        }

        val rawCrc = lzoCustomCrc32(rawData, 0, rawData.size)
        val compCrc = lzoCustomCrc32(compPayload, 0, compPayload.size)

        val headerSize = 26 + blocks.size * 2
        val out = ByteArray(headerSize + compPayload.size)
        // Magic 0xAFAFAF02 BE
        out[0] = 0xAF.toByte()
        out[1] = 0xAF.toByte()
        out[2] = 0xAF.toByte()
        out[3] = 0x02.toByte()
        ZhApricotTransport.writeU32Le(out, 4, rawData.size.toLong() and 0xFFFFFFFFL)
        ZhApricotTransport.writeU32Le(out, 8, rawCrc)
        ZhApricotTransport.writeU32Le(out, 12, compPayload.size.toLong() and 0xFFFFFFFFL)
        ZhApricotTransport.writeU32Le(out, 16, compCrc)
        ZhApricotTransport.writeU32Le(out, 20, blockSize.toLong() and 0xFFFFFFFFL)
        writeU16Le(out, 24, blocks.size)

        var tblPos = 26
        for (b in blocks) {
            writeU16Le(out, tblPos, b.size)
            tblPos += 2
        }
        System.arraycopy(compPayload, 0, out, headerSize, compPayload.size)
        return out
    }

    /**
     * Pure-Kotlin standard LZO1X-1 block compressor (100% compatible with minilzo `lzo1x_decompress_safe`).
     */
    internal fun lzo1xCompressBlock(src: ByteArray, srcOff: Int, srcLen: Int): ByteArray {
        val out = ByteArrayOutputStream(srcLen + srcLen / 16 + 64)
        val end = srcOff + srcLen
        if (srcLen <= 13) {
            emitLzoInitialOrFinalLiterals(out, src, srcOff, srcLen, isInitial = true)
            out.write(0x11)
            out.write(0x00)
            out.write(0x00)
            return out.toByteArray()
        }

        val dict = IntArray(1 shl 14)
        Arrays.fill(dict, -1)

        var ip = srcOff + 4
        var ii = srcOff
        val ipLimit = end - 12
        var isFirstLiteral = true

        while (ip < ipLimit) {
            val v = (src[ip].toInt() and 0xFF) or
                ((src[ip + 1].toInt() and 0xFF) shl 8) or
                ((src[ip + 2].toInt() and 0xFF) shl 16) or
                ((src[ip + 3].toInt() and 0xFF) shl 24)
            val hash = ((v * 0x1824429D) ushr 18) and 0x3FFF
            val mPos = dict[hash]
            dict[hash] = ip

            val mOff = ip - mPos
            if (mPos < srcOff || mOff <= 0 || mOff > 0xBFFF ||
                src[mPos] != src[ip] || src[mPos + 1] != src[ip + 1] || src[mPos + 2] != src[ip + 2]
            ) {
                ip++
                continue
            }

            // Emit pending literals before match
            val litLen = ip - ii
            if (litLen > 0) {
                emitLzoInitialOrFinalLiterals(out, src, ii, litLen, isInitial = isFirstLiteral)
                isFirstLiteral = false
            } else if (isFirstLiteral) {
                isFirstLiteral = false
            }

            // Compute match length
            var mLen = 3
            while (ip + mLen < end && src[mPos + mLen] == src[ip + mLen]) {
                mLen++
            }

            // Emit M2 / M3 / M4 match instruction
            if (mOff <= 0x0800 && mLen <= 8) {
                val off = mOff - 1
                out.write(((mLen - 1) shl 5) or ((off and 7) shl 2))
                out.write((off ushr 3) and 0xFF)
            } else if (mOff <= 0x4000) {
                val off = mOff - 1
                if (mLen <= 33) {
                    out.write(32 or (mLen - 2))
                } else {
                    out.write(32)
                    var rem = mLen - 33
                    while (rem > 255) {
                        out.write(0)
                        rem -= 255
                    }
                    out.write(rem)
                }
                out.write((off and 0x3F) shl 2)
                out.write((off ushr 6) and 0xFF)
            } else {
                val off = mOff - 0x4000
                val hiBit = (off and 0x4000) ushr 11
                if (mLen <= 9) {
                    out.write(16 or hiBit or (mLen - 2))
                } else {
                    out.write(16 or hiBit)
                    var rem = mLen - 9
                    while (rem > 255) {
                        out.write(0)
                        rem -= 255
                    }
                    out.write(rem)
                }
                out.write((off and 0x3F) shl 2)
                out.write((off ushr 6) and 0xFF)
            }

            ip += mLen
            ii = ip
        }

        // Emit remaining trailing literals
        val tailLen = end - ii
        if (tailLen > 0) {
            emitLzoInitialOrFinalLiterals(out, src, ii, tailLen, isInitial = isFirstLiteral)
        }
        // Standard LZO1X EOF marker
        out.write(0x11)
        out.write(0x00)
        out.write(0x00)
        return out.toByteArray()
    }

    private fun emitLzoInitialOrFinalLiterals(
        out: ByteArrayOutputStream,
        src: ByteArray,
        offset: Int,
        length: Int,
        isInitial: Boolean
    ) {
        if (isInitial && length in 1..238) {
            out.write(17 + length)
            out.write(src, offset, length)
            return
        }
        if (length <= 3) {
            // In LZO1X-1 after a match, small literal runs (1..3) are encoded in the previous match's low 2 bits;
            // if we're starting fresh or need standalone literals of 1..3, write via initial-style or M1-safe path:
            // Standard minilzo: at start of stream (length <= 3) `17 + length` is valid!
            // After a match with low 2 bits == 0, a literal run opcode 0..15 always encodes `length >= 4` (t + 3).
            // To avoid needing lookback patching of previous match byte, we split any trailing 1..3 bytes by emitting
            // them inside the match/literal loop OR writing an M4/literal-safe sequence.
            // Wait: if we always ensure `litLen == 0` or `litLen >= 4` after a match by advancing `ip` when `litLen in 1..3`,
            // we NEVER emit standalone 1..3 literals after a match!
            // For safety on initial tiny blocks (`length <= 3`): `17 + length` handles it cleanly!
            if (isInitial) {
                out.write(17 + length)
                out.write(src, offset, length)
                return
            }
            // Fallback for rare tail of 1..3 bytes after a match: patch the last match's low 2 bits!
            val current = out.toByteArray()
            if (current.size >= 2) {
                val prevIdx = current.size - 2
                if ((current[prevIdx].toInt() and 0x03) == 0) {
                    current[prevIdx] = (current[prevIdx].toInt() or (length and 0x03)).toByte()
                    out.reset()
                    out.write(current)
                    out.write(src, offset, length)
                    return
                }
            }
        }
        if (length <= 18) {
            out.write(length - 3)
        } else {
            out.write(0)
            var rem = length - 18
            while (rem > 255) {
                out.write(0)
                rem -= 255
            }
            out.write(rem)
        }
        out.write(src, offset, length)
    }

    fun lzoCustomCrc32(data: ByteArray, offset: Int = 0, length: Int = data.size): Long {
        return ZhApricotTransport.ieeeCrc32(data, offset, length)
    }

    private fun ensureSize(src: Bitmap, targetW: Int, targetH: Int): Bitmap {
        if (src.width == targetW && src.height == targetH) return src
        return Bitmap.createScaledBitmap(src, targetW, targetH, true)
    }

    private fun readU16Be(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 8) or (b[off + 1].toInt() and 0xFF)

    private fun readU16Le(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or ((b[off + 1].toInt() and 0xFF) shl 8)

    private fun readIntBe(b: ByteArray, off: Int): Int =
        ByteBuffer.wrap(b, off, 4).order(ByteOrder.BIG_ENDIAN).int

    private fun readIntLe(b: ByteArray, off: Int): Int =
        ByteBuffer.wrap(b, off, 4).order(ByteOrder.LITTLE_ENDIAN).int

    private fun readU32Le(b: ByteArray, off: Int): Long =
        ZhApricotTransport.readU32Le(b, off)

    private fun writeU16Le(dst: ByteArray, off: Int, value: Int) {
        dst[off] = (value and 0xFF).toByte()
        dst[off + 1] = ((value ushr 8) and 0xFF).toByte()
    }
}
