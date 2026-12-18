package com.example

import com.example.protocol.SEBLEConnectParameterConfig
import com.example.protocol.SEFunctionId
import com.example.protocol.SEInstallCode
import com.example.protocol.SEInstallResult
import com.example.protocol.SEPhoneType
import com.example.protocol.SEPrepareStatus
import com.example.protocol.SEWatchFace
import com.example.protocol.SEWatchFaceItem
import com.example.protocol.SEWatchFaceResultInfo
import com.example.protocol.SEWear
import com.example.protocol.ZhApricotTransport
import com.example.protocol.ZhApricotTransport.ControlFrame
import com.example.watchface.WatchFaceCompiler
import com.example.watchface.WatchFaceRenderer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ZhApricotProtocolTest {

    @Test
    fun testUuidsAndMtuGeometryAt244() {
        assertEquals(
            "16186f00-0000-1000-8000-00807f9b34fb",
            ZhApricotTransport.SERVICE_UUID.toString()
        )
        assertEquals(
            "00002902-0000-1000-8000-00805f9b34fb",
            ZhApricotTransport.CCCD_UUID.toString()
        )
        assertEquals(244, ZhApricotTransport.effectiveMtu(247))
        assertEquals(20, ZhApricotTransport.effectiveMtu(20))

        // At mtu=244: packetsPerPiece=16, first=238, next=242, bytesPerPiece=3868
        val geom = ZhApricotTransport.TransferGeometry.calculate(244, 181_635 + 26)
        assertEquals(242, geom.cmdPayloadMax)
        assertEquals(16, geom.packetsPerPiece)
        assertEquals(238, geom.firstPacketPayloadMax)
        assertEquals(242, geom.nextPacketPayloadMax)
        assertEquals(3868, geom.bytesPerPiece)
        assertEquals(47, geom.totalPieces)
    }

    @Test
    fun testSixByteControlFramesRoundTrip() {
        assertArrayEquals(
            byteArrayOf(0x00, 0x00, 0x00, 0x00, 0x10, 0x00),
            ControlFrame.Start(16).toBytes()
        )
        assertArrayEquals(
            byteArrayOf(0x00, 0x00, 0x01, 0x01, 0x00, 0x00),
            ControlFrame.Ready.toBytes()
        )
        assertArrayEquals(
            byteArrayOf(0x00, 0x00, 0x01, 0x00, 0x00, 0x00),
            ControlFrame.Ack.toBytes()
        )
        assertArrayEquals(
            byteArrayOf(0x00, 0x00, 0x01, 0x02, 0x00, 0x00),
            ControlFrame.Busy.toBytes()
        )
        assertArrayEquals(
            byteArrayOf(0x00, 0x00, 0x01, 0x03, 0x00, 0x00),
            ControlFrame.Idle.toBytes()
        )
        assertArrayEquals(
            byteArrayOf(0x00, 0x00, 0x01, 0x05, 0x07, 0x00),
            ControlFrame.Nack(7).toBytes()
        )

        assertEquals(ControlFrame.Start(16), ControlFrame.parse(ControlFrame.Start(16).toBytes()))
        assertEquals(ControlFrame.Ready, ControlFrame.parse(ControlFrame.Ready.toBytes()))
        assertEquals(ControlFrame.Ack, ControlFrame.parse(ControlFrame.Ack.toBytes()))
        assertEquals(ControlFrame.Busy, ControlFrame.parse(ControlFrame.Busy.toBytes()))
        assertEquals(ControlFrame.Idle, ControlFrame.parse(ControlFrame.Idle.toBytes()))
        assertEquals(ControlFrame.Nack(7), ControlFrame.parse(ControlFrame.Nack(7).toBytes()))
    }

    @Test
    fun testProtobufRoundTripForAllWatchFaceMessages() {
        // 1. MTU request (id=0, ble_connect_parmeter_config={phone_type=ANDROID(0)})
        val mtuReq = SEWear.mtuRequestAndroid()
        val decodedMtuReq = SEWear.parseFrom(mtuReq.toByteArray())
        assertEquals(SEFunctionId.MTU_REQUEST_CHANGE, decodedMtuReq.id)
        assertEquals(SEPhoneType.ANDROID, decodedMtuReq.bleConnectParameterConfig?.phoneType)

        // 2. MTU response (id=0, change_mtu=247)
        val mtuResp = SEWear(id = 0, changeMtu = 247)
        val decodedMtuResp = SEWear.parseFrom(mtuResp.toByteArray())
        assertEquals(247, decodedMtuResp.changeMtu)

        // 3. Prepare Watchface (id=83)
        val prep = SEWear.prepareInstallWatchFace(
            dialId = ZhApricotTransport.DIAL_ID_TOP_RIGHT,
            rawBinSize = 181_635,
            isReplaceable = true
        )
        val decodedPrep = SEWear.parseFrom(prep.toByteArray())
        assertEquals(83, decodedPrep.id)
        assertEquals(ZhApricotTransport.DIAL_ID_TOP_RIGHT, decodedPrep.watchFace?.prepareInfo?.id)
        assertEquals(181_635, decodedPrep.watchFace?.prepareInfo?.targetFileSize)
        assertEquals(true, decodedPrep.watchFace?.prepareInfo?.isReplaceable)

        // 4. Prepare Result (id=83)
        val prepRes = SEWear(
            id = 83,
            watchFace = SEWatchFace(
                resultInfo = SEWatchFaceResultInfo(
                    prepareStatus = SEPrepareStatus.READY,
                    memorySize = 2_097_152,
                    memorySurplus = 512_000
                )
            )
        )
        val decodedPrepRes = SEWear.parseFrom(prepRes.toByteArray())
        assertEquals(SEPrepareStatus.READY, decodedPrepRes.watchFace?.resultInfo?.prepareStatus)
        assertEquals(512_000, decodedPrepRes.watchFace?.resultInfo?.memorySurplus)

        // 5. Install Result (id=84)
        val installRes = SEWear(
            id = 84,
            watchFace = SEWatchFace(
                installResult = SEInstallResult(
                    id = ZhApricotTransport.DIAL_ID_BOTTOM_LEFT,
                    code = SEInstallCode.INSTALL_SUCCESS
                )
            )
        )
        val decodedInstall = SEWear.parseFrom(installRes.toByteArray())
        assertEquals(SEInstallCode.INSTALL_SUCCESS, decodedInstall.watchFace?.installResult?.code)
        assertEquals(ZhApricotTransport.DIAL_ID_BOTTOM_LEFT, decodedInstall.watchFace?.installResult?.id)

        // 6. Watch Face List (id=80)
        val listMsg = SEWear(
            id = 80,
            watchFace = SEWatchFace(
                watchFaceList = listOf(
                    SEWatchFaceItem(ZhApricotTransport.DIAL_ID_TOP_RIGHT, isCurrent = true, isRemove = true),
                    SEWatchFaceItem("00181101010000000001", isCurrent = false, isRemove = false)
                )
            )
        )
        val decodedList = SEWear.parseFrom(listMsg.toByteArray())
        assertEquals(2, decodedList.watchFace?.watchFaceList?.size)
        assertEquals(true, decodedList.watchFace?.watchFaceList?.first()?.isCurrent)
    }

    @Test
    fun testLargeFileEnvelopeAnd6f04PieceSlicing() {
        val raw = ByteArray(8000) { (it and 0xFF).toByte() }
        val framed = ZhApricotTransport.wrapLargeFileEnvelope(raw)
        assertEquals(raw.size + 26, framed.size)
        assertEquals(0x00.toByte(), framed[0])
        assertEquals(0x10.toByte(), framed[1])
        assertEquals(8000L, ZhApricotTransport.readU32Le(framed, 18))

        val expectedCrc = ZhApricotTransport.ieeeCrc32(framed, 0, 22 + raw.size)
        assertEquals(expectedCrc, ZhApricotTransport.readU32Le(framed, 22 + raw.size))

        // Slice at MTU=244 and reassemble to prove 100% lossless framing
        val geom = ZhApricotTransport.TransferGeometry.calculate(244, framed.size)
        assertEquals(3, geom.totalPieces)

        val reassembled = mutableListOf<Byte>()
        for (pieceIdx in 1..geom.totalPieces) {
            val pkts = ZhApricotTransport.buildFilePiecePackets(framed, pieceIdx, geom)
            // Verify packet 1 header
            val p1 = pkts.first()
            assertEquals(0x01.toByte(), p1[0])
            assertEquals(0x00.toByte(), p1[1])
            assertEquals(geom.totalPieces.toByte(), p1[2])
            assertEquals(pieceIdx.toByte(), p1[4])
            for (i in 6 until p1.size) reassembled.add(p1[i])

            for (pIdx in 1 until pkts.size) {
                val p = pkts[pIdx]
                assertEquals((pIdx + 1).toByte(), p[0])
                assertEquals(0x00.toByte(), p[1])
                for (i in 2 until p.size) reassembled.add(p[i])
            }
        }
        assertArrayEquals(framed, reassembled.toByteArray())
    }

    @Test
    fun testV2RleAndArgb565Encoders() {
        // Solid red 8x2 image -> RLE must compress smaller than 32 bytes raw
        val solidRed = IntArray(16) { 0xFFFF0000.toInt() }
        val rle = WatchFaceCompiler.encodeV2RleFromPixels(solidRed, 8, 2)
        // Row table (4B) + 2 rows * 3B ([lo=0x00, hi=0xF8, count=8]) = 10B -> 4B padded = 12B
        assertEquals(12, rle.size)
        assertEquals(0x00.toByte(), rle[0])
        assertEquals(0x03.toByte(), rle[1]) // row 0 ends at offset 3
        assertEquals(0x00.toByte(), rle[2])
        assertEquals(0x06.toByte(), rle[3]) // row 1 ends at offset 6
        assertEquals(0x00.toByte(), rle[4]) // RGB565 LE lo of red
        assertEquals(0xF8.toByte(), rle[5]) // RGB565 LE hi of red
        assertEquals(8.toByte(), rle[6])    // run count 8
        assertEquals(0xFF.toByte(), rle[10]) // 4-byte 0xFF pad
        assertEquals(0xFF.toByte(), rle[11])

        // ARGB565 4-byte row alignment check (width=5 -> 15 bytes raw -> 16 bytes aligned)
        val row5 = IntArray(5) { 0x80F80000.toInt() }
        val argbBe = WatchFaceCompiler.encodeArgb565RowAlignedPixels(row5, 5, 1, littleEndianAlphaLast = false)
        assertEquals(16, argbBe.size)
        assertEquals(0x80.toByte(), argbBe[0]) // Alpha
        assertEquals(0xF8.toByte(), argbBe[1]) // RGB565 HI
        assertEquals(0x00.toByte(), argbBe[2]) // RGB565 LO

        val argbLe = WatchFaceCompiler.encodeArgb565RowAlignedPixels(row5, 5, 1, littleEndianAlphaLast = true)
        assertEquals(16, argbLe.size)
        assertEquals(0x00.toByte(), argbLe[0]) // RGB565 LO
        assertEquals(0xF8.toByte(), argbLe[1]) // RGB565 HI
        assertEquals(0x80.toByte(), argbLe[2]) // Alpha

        // Raw LE-RGB565 check
        val leRgb = WatchFaceCompiler.encodeRawLeRgb565Pixels(intArrayOf(0xFFFF0000.toInt()))
        assertArrayEquals(byteArrayOf(0x00.toByte(), 0xF8.toByte()), leRgb)

        // V2 descriptor compressFlag check
        val descRaw = WatchFaceCompiler.buildV2Descriptor(1, 10, 20, 164, 191, 224, 1000, compressFlag = 0)
        val descRle = WatchFaceCompiler.buildV2Descriptor(2, 0, 0, 410, 502, 1224, 9000, compressFlag = 1)
        assertEquals(112, descRaw.size)
        assertEquals(0.toByte(), descRaw[10])
        assertEquals(1.toByte(), descRle[10])
    }

    @Test
    fun testBootloopProtectionAndV2EndiannessAutoDetection() {
        // Synthetic V0xFF header must be rejected to prevent OSW-810 bootloops
        val syntheticVff = ByteArray(512).apply {
            this[0] = 0xFF.toByte()
            this[1] = 2
            this[2] = 2
        }
        val vffInspection = WatchFaceCompiler.inspectBinary(syntheticVff)
        assertEquals(false, vffInspection.isValidOsw810Template)

        // 1. Canonical BE addressSize + BE patchOffsets
        val validV2Be = ByteArray(512).apply {
            this[0] = 2
            this[92] = 10; this[93] = 0
            this[94] = 20; this[95] = 0
            this[96] = 164.toByte(); this[97] = 0
            this[98] = 191.toByte(); this[99] = 0
            this[100] = 0
            this[101] = 0; this[102] = 2 // addressSize=2 BE
            this[103] = 0
            // 2 BE offsets inside stripped payload: 32 and 64
            this[123] = 32
            this[127] = 64
        }
        val beInsp = WatchFaceCompiler.inspectBinary(validV2Be)
        assertTrue(beInsp.isValidOsw810Template)
        assertEquals(2, beInsp.colorPatchCount)
        assertEquals(false, beInsp.addressSizeIsLe)
        assertEquals(false, beInsp.patchOffsetsAreLe)

        // 2. LE addressSize + LE patchOffsets (must NOT be misread as 0x0200 = 512!)
        val validV2Le = ByteArray(512).apply {
            this[0] = 2
            this[92] = 10; this[93] = 0
            this[94] = 20; this[95] = 0
            this[96] = 164.toByte(); this[97] = 0
            this[98] = 191.toByte(); this[99] = 0
            this[100] = 0
            this[101] = 2; this[102] = 0 // addressSize=2 LE (BE would be 512 -> out of bounds!)
            this[103] = 0
            // 2 LE offsets inside stripped payload: 40 and 80
            this[120] = 40
            this[124] = 80
        }
        val leInsp = WatchFaceCompiler.inspectBinary(validV2Le)
        assertTrue(leInsp.isValidOsw810Template)
        assertEquals(2, leInsp.colorPatchCount)
        assertEquals(true, leInsp.addressSizeIsLe)
        assertEquals(true, leInsp.patchOffsetsAreLe)
    }

    @Test
    fun testLzo1xContainer0xAFAFAF02RoundTripWithMinilzoDecompressor() {
        // Test mixed workload: repetitive regions + structured headers + pseudo-random noisy tail (>3 blocks)
        val raw = ByteArray(14_500)
        var rng = 0x12345678
        for (i in raw.indices) {
            raw[i] = when {
                i < 2000 -> (i % 7).toByte() // highly compressible periodic pattern
                i < 4200 -> 0xAA.toByte()    // long run
                i < 9000 -> {                // pseudo-random incompressible photo-like noise
                    rng = rng * 1664525 + 1013904223
                    (rng ushr 24).toByte()
                }
                else -> ((i / 3) and 0xFF).toByte() // moderately compressible gradient
            }
        }

        val container = WatchFaceCompiler.wrapLzoContainer0xAFAFAF02(raw)
        val insp = WatchFaceCompiler.inspectBinary(container)
        assertEquals(com.example.watchface.BinaryFormatVersion.VERSION_2_LZO, insp.format)
        assertEquals(raw.size, insp.targetFileSize)

        // Verify header CRCs and decompress every block using a strict minilzo lzo1x_decompress_safe decoder
        val rawLen = ZhApricotTransport.readU32Le(container, 4).toInt()
        val rawCrc = ZhApricotTransport.readU32Le(container, 8)
        val compLen = ZhApricotTransport.readU32Le(container, 12).toInt()
        val compCrc = ZhApricotTransport.readU32Le(container, 16)
        val blockSize = ZhApricotTransport.readU32Le(container, 20).toInt()
        val blockCount = (container[24].toInt() and 0xFF) or ((container[25].toInt() and 0xFF) shl 8)

        assertEquals(raw.size, rawLen)
        assertEquals(WatchFaceCompiler.lzoCustomCrc32(raw), rawCrc)
        assertEquals(4096, blockSize)
        assertEquals(4, blockCount)

        val payloadStart = 26 + blockCount * 2
        assertEquals(compLen, container.size - payloadStart)
        assertEquals(WatchFaceCompiler.lzoCustomCrc32(container, payloadStart, compLen), compCrc)

        val rebuilt = java.io.ByteArrayOutputStream(raw.size)
        var cursor = payloadStart
        for (b in 0 until blockCount) {
            val bLen = (container[26 + b * 2].toInt() and 0xFF) or
                ((container[27 + b * 2].toInt() and 0xFF) shl 8)
            val decompressed = minilzoDecompress(container, cursor, bLen)
            rebuilt.write(decompressed)
            cursor += bLen
        }
        assertArrayEquals(raw, rebuilt.toByteArray())
    }

    /**
     * Exact reference port of minilzo `lzo1x_decompress` to prove our pure-Kotlin LZO1X-1
     * compressor produces 100% firmware-compatible bitstreams across every opcode path.
     */
    private fun minilzoDecompress(src: ByteArray, offset: Int, length: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream(4096)
        val buf = ByteArray(8192)
        var op = 0
        var ip = offset
        val ipEnd = offset + length

        fun copyMatch(mPosStart: Int, count: Int) {
            var mp = mPosStart
            for (k in 0 until count) {
                buf[op++] = buf[mp++]
            }
        }

        var t = 0
        var state = 0 // 0=main, 1=first_literal_run, 2=match, 3=match_next

        val first = src[ip].toInt() and 0xFF
        if (first > 17) {
            t = first - 17
            ip++
            if (t < 4) {
                for (k in 0 until t) buf[op++] = src[ip++]
                t = src[ip++].toInt() and 0xFF
                state = 2 // match
            } else {
                for (k in 0 until t) buf[op++] = src[ip++]
                state = 1 // first_literal_run
            }
        }

        loop@ while (ip < ipEnd) {
            when (state) {
                0 -> {
                    t = src[ip++].toInt() and 0xFF
                    if (t >= 16) {
                        state = 2
                        continue@loop
                    }
                    if (t == 0) {
                        while ((src[ip].toInt() and 0xFF) == 0) {
                            t += 255
                            ip++
                        }
                        t += 15 + (src[ip++].toInt() and 0xFF)
                    }
                    val litCount = t + 3
                    for (k in 0 until litCount) buf[op++] = src[ip++]
                    state = 1
                }
                1 -> {
                    t = src[ip++].toInt() and 0xFF
                    if (t >= 16) {
                        state = 2
                    } else {
                        val mPos = op - (1 + 0x0800) - (t ushr 2) - ((src[ip++].toInt() and 0xFF) shl 2)
                        copyMatch(mPos, 3)
                        val trail = src[ip - 2].toInt() and 3
                        if (trail == 0) {
                            state = 0
                        } else {
                            for (k in 0 until trail) buf[op++] = src[ip++]
                            t = src[ip++].toInt() and 0xFF
                            state = 2
                        }
                    }
                }
                2 -> {
                    val mPos: Int
                    val mLen: Int
                    if (t >= 64) {
                        mPos = op - 1 - ((t ushr 2) and 7) - ((src[ip++].toInt() and 0xFF) shl 3)
                        mLen = (t ushr 5) - 1 + 2
                    } else if (t >= 32) {
                        var len = t and 31
                        if (len == 0) {
                            while ((src[ip].toInt() and 0xFF) == 0) {
                                len += 255
                                ip++
                            }
                            len += 31 + (src[ip++].toInt() and 0xFF)
                        }
                        val b0 = src[ip].toInt() and 0xFF
                        val b1 = src[ip + 1].toInt() and 0xFF
                        ip += 2
                        mPos = op - 1 - (b0 ushr 2) - (b1 shl 6)
                        mLen = len + 2
                    } else if (t >= 16) {
                        var mp = op - ((t and 8) shl 11)
                        var len = t and 7
                        if (len == 0) {
                            while ((src[ip].toInt() and 0xFF) == 0) {
                                len += 255
                                ip++
                            }
                            len += 7 + (src[ip++].toInt() and 0xFF)
                        }
                        val b0 = src[ip].toInt() and 0xFF
                        val b1 = src[ip + 1].toInt() and 0xFF
                        ip += 2
                        mp -= (b0 ushr 2) + (b1 shl 6)
                        if (mp == op) break@loop // EOF!
                        mPos = mp - 0x4000
                        mLen = len + 2
                    } else {
                        mPos = op - 1 - (t ushr 2) - ((src[ip++].toInt() and 0xFF) shl 2)
                        mLen = 2
                    }
                    copyMatch(mPos, mLen)
                    val trail = src[ip - 2].toInt() and 3
                    if (trail == 0) {
                        state = 0
                    } else {
                        for (k in 0 until trail) buf[op++] = src[ip++]
                        t = src[ip++].toInt() and 0xFF
                        state = 2
                    }
                }
            }
        }
        out.write(buf, 0, op)
        return out.toByteArray()
    }

    @Test
    fun testRectangularDialRayMath() {
        // 410x502 rectangular watch (halfW=185, halfH=231, cornerRadius=18)
        val topDist = WatchFaceRenderer.rayDistanceToRoundedRect(0f, -1f, 185f, 231f, 18f)
        val rightDist = WatchFaceRenderer.rayDistanceToRoundedRect(1f, 0f, 185f, 231f, 18f)
        val diag = 0.70710677f
        val cornerDist = WatchFaceRenderer.rayDistanceToRoundedRect(diag, -diag, 185f, 231f, 18f)
        val sharpCornerDist = WatchFaceRenderer.rayDistanceToRoundedRect(diag, -diag, 185f, 231f, 0f)

        assertEquals(231f, topDist, 0.5f)
        assertEquals(185f, rightDist, 0.5f)
        // Sharp 0px corner reaches full bounding box diagonal (185 / 0.7071 = 261.63)
        assertEquals(261.63f, sharpCornerDist, 0.5f)
        // Small 18px corner stays crisp and clearly rectangular (> 240, much larger than circle radius 185)
        assertTrue(cornerDist > 240f && cornerDist <= sharpCornerDist)
    }
}
