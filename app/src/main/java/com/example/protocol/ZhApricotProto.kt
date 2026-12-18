package com.example.protocol

import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

/**
 * Pure-Kotlin proto2 wire codec for the ZH Apricot (ZH_SDK_20250904_V2.2.2) WearProtos.SEWear schema
 * used by oraimo Watch ES 2 (OSW-810).
 */
object SEFunctionId {
    const val MTU_REQUEST_CHANGE = 0
    const val GET_WATCH_FACE_LIST = 80
    const val SET_WATCH_FACE = 81
    const val REMOVE_WATCH_FACE = 82
    const val PREPARE_INSTALL_WATCH_FACE = 83
    const val REPORT_INSTALL_WATCH_FACE_RESULT = 84
    const val REQUEST_DEVICE_WATCH_FACE_CONFIG = 85
    const val SET_DEVICE_WATCH_FACE_CONFIG = 86
    const val REQUEST_BREAKPOINT_CONTINUATION_STATE = 148

    fun nameOf(id: Int): String = when (id) {
        MTU_REQUEST_CHANGE -> "MTU_REQUEST_CHANGE"
        GET_WATCH_FACE_LIST -> "GET_WATCH_FACE_LIST"
        SET_WATCH_FACE -> "SET_WATCH_FACE"
        REMOVE_WATCH_FACE -> "REMOVE_WATCH_FACE"
        PREPARE_INSTALL_WATCH_FACE -> "PREPARE_INSTALL_WATCH_FACE"
        REPORT_INSTALL_WATCH_FACE_RESULT -> "REPORT_INSTALL_WATCH_FACE_RESULT"
        REQUEST_DEVICE_WATCH_FACE_CONFIG -> "REQUEST_DEVICE_WATCH_FACE_CONFIG"
        SET_DEVICE_WATCH_FACE_CONFIG -> "SET_DEVICE_WATCH_FACE_CONFIG"
        REQUEST_BREAKPOINT_CONTINUATION_STATE -> "REQUEST_BREAKPOINT_CONTINUATION_STATE"
        else -> "FUNC_$id"
    }
}

enum class SEPhoneType(val value: Int) {
    ANDROID(0),
    IOS(1);

    companion object {
        fun fromValue(v: Int): SEPhoneType = entries.firstOrNull { it.value == v } ?: ANDROID
    }
}

enum class SEErrorCode(val value: Int) {
    NO_ERROR(0),
    NOT_SUPPORT(1),
    DEPENDENCY_NOT_READY(2),
    SET_FAILED(3),
    PARAM_ERROR(4),
    UNKNOWN(255);

    companion object {
        fun fromValue(v: Int): SEErrorCode = entries.firstOrNull { it.value == v } ?: UNKNOWN
    }
}

enum class SEPrepareStatus(val value: Int, val label: String) {
    READY(0, "Ready"),
    BUSY(1, "Watch Busy"),
    DUPLICATED(2, "Duplicated Dial ID"),
    LOW_STORAGE(3, "Low Storage"),
    LOW_BATTERY(4, "Low Battery"),
    DOWNGRADE(5, "Downgrade Rejected"),
    LOW_STORAGE_TO_ASK_DELETE(6, "Storage Full — Delete a Watch Face");

    companion object {
        fun fromValue(v: Int): SEPrepareStatus = entries.firstOrNull { it.value == v } ?: BUSY
    }
}

enum class SESettingResult(val value: Int) {
    SUCCESS(0),
    FAIL(1),
    USED_NOW(2);

    companion object {
        fun fromValue(v: Int): SESettingResult = entries.firstOrNull { it.value == v } ?: FAIL
    }
}

enum class SEInstallCode(val value: Int, val label: String) {
    VERIFY_FAILED(0, "CRC / Binary Verification Failed"),
    INSTALL_FAILED(1, "Install Failed on Watch"),
    INSTALL_SUCCESS(2, "Installed & Applied");

    companion object {
        fun fromValue(v: Int): SEInstallCode = entries.firstOrNull { it.value == v } ?: INSTALL_FAILED
    }
}

data class SEBLEConnectParameterConfig(
    val configChangeMtu: Int? = null,
    val configOtaIntervalMin: Int? = null,
    val configOtaIntervalMax: Int? = null,
    val phoneType: SEPhoneType? = null
) {
    fun toByteArray(): ByteArray {
        val out = ProtoWireWriter()
        configChangeMtu?.let { out.writeVarintField(1, it.toLong() and 0xFFFFFFFFL) }
        configOtaIntervalMin?.let { out.writeVarintField(2, it.toLong() and 0xFFFFFFFFL) }
        configOtaIntervalMax?.let { out.writeVarintField(3, it.toLong() and 0xFFFFFFFFL) }
        phoneType?.let { out.writeVarintField(4, it.value.toLong()) }
        return out.toByteArray()
    }

    companion object {
        fun parseFrom(bytes: ByteArray): SEBLEConnectParameterConfig {
            val reader = ProtoWireReader(bytes)
            var mtu: Int? = null
            var minInt: Int? = null
            var maxInt: Int? = null
            var phone: SEPhoneType? = null
            while (!reader.isAtEnd()) {
                val tag = reader.readTag() ?: break
                when (tag.fieldNumber) {
                    1 -> mtu = reader.readVarint().toInt()
                    2 -> minInt = reader.readVarint().toInt()
                    3 -> maxInt = reader.readVarint().toInt()
                    4 -> phone = SEPhoneType.fromValue(reader.readVarint().toInt())
                    else -> reader.skipField(tag.wireType)
                }
            }
            return SEBLEConnectParameterConfig(mtu, minInt, maxInt, phone)
        }
    }
}

data class SEWatchFaceItem(
    val id: String,
    val isCurrent: Boolean,
    val isRemove: Boolean? = null
) {
    fun toByteArray(): ByteArray {
        val out = ProtoWireWriter()
        out.writeStringField(1, id)
        out.writeVarintField(2, if (isCurrent) 1L else 0L)
        isRemove?.let { out.writeVarintField(3, if (it) 1L else 0L) }
        return out.toByteArray()
    }

    companion object {
        fun parseFrom(bytes: ByteArray): SEWatchFaceItem {
            val reader = ProtoWireReader(bytes)
            var id = ""
            var isCurrent = false
            var isRemove: Boolean? = null
            while (!reader.isAtEnd()) {
                val tag = reader.readTag() ?: break
                when (tag.fieldNumber) {
                    1 -> id = reader.readString()
                    2 -> isCurrent = reader.readVarint() != 0L
                    3 -> isRemove = reader.readVarint() != 0L
                    else -> reader.skipField(tag.wireType)
                }
            }
            return SEWatchFaceItem(id, isCurrent, isRemove)
        }
    }
}

data class SEWatchFacePrepareInfo(
    val id: String,
    val targetFileSize: Int,
    val transferFileSize: Int,
    val isReplaceable: Boolean? = true,
    val watchFaceFileConfig: Int? = null
) {
    fun toByteArray(): ByteArray {
        val out = ProtoWireWriter()
        out.writeStringField(1, id)
        out.writeVarintField(2, targetFileSize.toLong() and 0xFFFFFFFFL)
        out.writeVarintField(3, transferFileSize.toLong() and 0xFFFFFFFFL)
        isReplaceable?.let { out.writeVarintField(4, if (it) 1L else 0L) }
        watchFaceFileConfig?.let { out.writeVarintField(6, it.toLong() and 0xFFFFFFFFL) }
        return out.toByteArray()
    }

    companion object {
        fun parseFrom(bytes: ByteArray): SEWatchFacePrepareInfo {
            val reader = ProtoWireReader(bytes)
            var id = ""
            var targetSize = 0
            var transferSize = 0
            var replaceable: Boolean? = null
            var config: Int? = null
            while (!reader.isAtEnd()) {
                val tag = reader.readTag() ?: break
                when (tag.fieldNumber) {
                    1 -> id = reader.readString()
                    2 -> targetSize = reader.readVarint().toInt()
                    3 -> transferSize = reader.readVarint().toInt()
                    4 -> replaceable = reader.readVarint() != 0L
                    6 -> config = reader.readVarint().toInt()
                    else -> reader.skipField(tag.wireType)
                }
            }
            return SEWatchFacePrepareInfo(id, targetSize, transferSize, replaceable, config)
        }
    }
}

data class SEWatchFaceResultInfo(
    val prepareStatus: SEPrepareStatus,
    val memorySize: Int? = null,
    val memorySurplus: Int? = null
) {
    fun toByteArray(): ByteArray {
        val out = ProtoWireWriter()
        out.writeVarintField(1, prepareStatus.value.toLong())
        memorySize?.let { out.writeVarintField(2, it.toLong() and 0xFFFFFFFFL) }
        memorySurplus?.let { out.writeVarintField(3, it.toLong() and 0xFFFFFFFFL) }
        return out.toByteArray()
    }

    companion object {
        fun parseFrom(bytes: ByteArray): SEWatchFaceResultInfo {
            val reader = ProtoWireReader(bytes)
            var status = SEPrepareStatus.READY
            var memSize: Int? = null
            var memSurplus: Int? = null
            while (!reader.isAtEnd()) {
                val tag = reader.readTag() ?: break
                when (tag.fieldNumber) {
                    1 -> status = SEPrepareStatus.fromValue(reader.readVarint().toInt())
                    2 -> memSize = reader.readVarint().toInt()
                    3 -> memSurplus = reader.readVarint().toInt()
                    else -> reader.skipField(tag.wireType)
                }
            }
            return SEWatchFaceResultInfo(status, memSize, memSurplus)
        }
    }
}

data class SEInstallResult(
    val id: String,
    val code: SEInstallCode
) {
    fun toByteArray(): ByteArray {
        val out = ProtoWireWriter()
        out.writeStringField(1, id)
        out.writeVarintField(2, code.value.toLong())
        return out.toByteArray()
    }

    companion object {
        fun parseFrom(bytes: ByteArray): SEInstallResult {
            val reader = ProtoWireReader(bytes)
            var id = ""
            var code = SEInstallCode.INSTALL_FAILED
            while (!reader.isAtEnd()) {
                val tag = reader.readTag() ?: break
                when (tag.fieldNumber) {
                    1 -> id = reader.readString()
                    2 -> code = SEInstallCode.fromValue(reader.readVarint().toInt())
                    else -> reader.skipField(tag.wireType)
                }
            }
            return SEInstallResult(id, code)
        }
    }
}

data class SEWatchFace(
    val watchFaceList: List<SEWatchFaceItem>? = null,
    val id: String? = null,
    val settingResult: SESettingResult? = null,
    val prepareInfo: SEWatchFacePrepareInfo? = null,
    val resultInfo: SEWatchFaceResultInfo? = null,
    val installResult: SEInstallResult? = null
) {
    fun toByteArray(): ByteArray {
        val out = ProtoWireWriter()
        watchFaceList?.let { items ->
            val listWriter = ProtoWireWriter()
            items.forEach { listWriter.writeBytesField(1, it.toByteArray()) }
            out.writeBytesField(1, listWriter.toByteArray())
        }
        id?.let { out.writeStringField(2, it) }
        settingResult?.let { out.writeVarintField(3, it.value.toLong()) }
        prepareInfo?.let { out.writeBytesField(4, it.toByteArray()) }
        resultInfo?.let { out.writeBytesField(5, it.toByteArray()) }
        installResult?.let { out.writeBytesField(6, it.toByteArray()) }
        return out.toByteArray()
    }

    companion object {
        fun parseFrom(bytes: ByteArray): SEWatchFace {
            val reader = ProtoWireReader(bytes)
            var list: List<SEWatchFaceItem>? = null
            var id: String? = null
            var settingResult: SESettingResult? = null
            var prepareInfo: SEWatchFacePrepareInfo? = null
            var resultInfo: SEWatchFaceResultInfo? = null
            var installResult: SEInstallResult? = null
            while (!reader.isAtEnd()) {
                val tag = reader.readTag() ?: break
                when (tag.fieldNumber) {
                    1 -> {
                        val listBytes = reader.readBytes()
                        val listReader = ProtoWireReader(listBytes)
                        val parsed = mutableListOf<SEWatchFaceItem>()
                        while (!listReader.isAtEnd()) {
                            val itemTag = listReader.readTag() ?: break
                            if (itemTag.fieldNumber == 1) {
                                parsed.add(SEWatchFaceItem.parseFrom(listReader.readBytes()))
                            } else {
                                listReader.skipField(itemTag.wireType)
                            }
                        }
                        list = parsed
                    }
                    2 -> id = reader.readString()
                    3 -> settingResult = SESettingResult.fromValue(reader.readVarint().toInt())
                    4 -> prepareInfo = SEWatchFacePrepareInfo.parseFrom(reader.readBytes())
                    5 -> resultInfo = SEWatchFaceResultInfo.parseFrom(reader.readBytes())
                    6 -> installResult = SEInstallResult.parseFrom(reader.readBytes())
                    else -> reader.skipField(tag.wireType)
                }
            }
            return SEWatchFace(list, id, settingResult, prepareInfo, resultInfo, installResult)
        }
    }
}

data class SEBreakpointContinuation(
    val sn: Int,
    val state: Boolean,
    val support: Boolean
) {
    fun toByteArray(): ByteArray {
        val out = ProtoWireWriter()
        out.writeVarintField(1, sn.toLong() and 0xFFFFFFFFL)
        out.writeVarintField(2, if (state) 1L else 0L)
        out.writeVarintField(3, if (support) 1L else 0L)
        return out.toByteArray()
    }

    companion object {
        fun parseFrom(bytes: ByteArray): SEBreakpointContinuation {
            val reader = ProtoWireReader(bytes)
            var sn = 0
            var state = false
            var support = false
            while (!reader.isAtEnd()) {
                val tag = reader.readTag() ?: break
                when (tag.fieldNumber) {
                    1 -> sn = reader.readVarint().toInt()
                    2 -> state = reader.readVarint() != 0L
                    3 -> support = reader.readVarint() != 0L
                    else -> reader.skipField(tag.wireType)
                }
            }
            return SEBreakpointContinuation(sn, state, support)
        }
    }
}

data class SELargeFile(
    val breakpointContinuation: SEBreakpointContinuation? = null
) {
    fun toByteArray(): ByteArray {
        val out = ProtoWireWriter()
        breakpointContinuation?.let { out.writeBytesField(5, it.toByteArray()) }
        return out.toByteArray()
    }

    companion object {
        fun parseFrom(bytes: ByteArray): SELargeFile {
            val reader = ProtoWireReader(bytes)
            var bp: SEBreakpointContinuation? = null
            while (!reader.isAtEnd()) {
                val tag = reader.readTag() ?: break
                when (tag.fieldNumber) {
                    5 -> bp = SEBreakpointContinuation.parseFrom(reader.readBytes())
                    else -> reader.skipField(tag.wireType)
                }
            }
            return SELargeFile(bp)
        }
    }
}

data class SEWear(
    val id: Int,
    val changeMtu: Int? = null,
    val watchFace: SEWatchFace? = null,
    val largeFile: SELargeFile? = null,
    val bleConnectParameterConfig: SEBLEConnectParameterConfig? = null,
    val errorCode: SEErrorCode? = null
) {
    fun toByteArray(): ByteArray {
        val out = ProtoWireWriter()
        out.writeVarintField(1, id.toLong() and 0xFFFFFFFFL)
        changeMtu?.let { out.writeVarintField(2, it.toLong() and 0xFFFFFFFFL) }
        watchFace?.let { out.writeBytesField(7, it.toByteArray()) }
        largeFile?.let { out.writeBytesField(11, it.toByteArray()) }
        bleConnectParameterConfig?.let { out.writeBytesField(99, it.toByteArray()) }
        errorCode?.let { out.writeVarintField(100, it.value.toLong()) }
        return out.toByteArray()
    }

    fun summary(): String {
        val parts = mutableListOf("id=${SEFunctionId.nameOf(id)}($id)")
        changeMtu?.let { parts.add("change_mtu=$it") }
        bleConnectParameterConfig?.let { parts.add("ble_cfg(phone=${it.phoneType})") }
        watchFace?.let { wf ->
            wf.id?.let { parts.add("wf.id=$it") }
            wf.settingResult?.let { parts.add("setting=$it") }
            wf.prepareInfo?.let { parts.add("prep(id=${it.id}, size=${it.targetFileSize})") }
            wf.resultInfo?.let {
                parts.add("prepRes=${it.prepareStatus}(mem=${it.memorySize}, free=${it.memorySurplus})")
            }
            wf.installResult?.let { parts.add("install=${it.code}(id=${it.id})") }
            wf.watchFaceList?.let { parts.add("wfList(${it.size} items)") }
        }
        largeFile?.breakpointContinuation?.let {
            parts.add("bp(sn=${it.sn}, state=${it.state}, support=${it.support})")
        }
        errorCode?.let { parts.add("err=$it") }
        return "SEWear{${parts.joinToString(", ")}}"
    }

    companion object {
        fun parseFrom(bytes: ByteArray): SEWear {
            val reader = ProtoWireReader(bytes)
            var id = -1
            var changeMtu: Int? = null
            var watchFace: SEWatchFace? = null
            var largeFile: SELargeFile? = null
            var bleCfg: SEBLEConnectParameterConfig? = null
            var errorCode: SEErrorCode? = null

            while (!reader.isAtEnd()) {
                val tag = reader.readTag() ?: break
                when (tag.fieldNumber) {
                    1 -> id = reader.readVarint().toInt()
                    2 -> changeMtu = reader.readVarint().toInt()
                    7 -> watchFace = SEWatchFace.parseFrom(reader.readBytes())
                    11 -> largeFile = SELargeFile.parseFrom(reader.readBytes())
                    99 -> bleCfg = SEBLEConnectParameterConfig.parseFrom(reader.readBytes())
                    100 -> errorCode = SEErrorCode.fromValue(reader.readVarint().toInt())
                    else -> reader.skipField(tag.wireType)
                }
            }
            return SEWear(
                id = id,
                changeMtu = changeMtu,
                watchFace = watchFace,
                largeFile = largeFile,
                bleConnectParameterConfig = bleCfg,
                errorCode = errorCode
            )
        }

        fun mtuRequestAndroid(): SEWear = SEWear(
            id = SEFunctionId.MTU_REQUEST_CHANGE,
            bleConnectParameterConfig = SEBLEConnectParameterConfig(phoneType = SEPhoneType.ANDROID)
        )

        fun getWatchFaceList(): SEWear = SEWear(id = SEFunctionId.GET_WATCH_FACE_LIST)

        fun setWatchFace(dialId: String): SEWear = SEWear(
            id = SEFunctionId.SET_WATCH_FACE,
            watchFace = SEWatchFace(id = dialId)
        )

        fun removeWatchFace(dialId: String): SEWear = SEWear(
            id = SEFunctionId.REMOVE_WATCH_FACE,
            watchFace = SEWatchFace(id = dialId)
        )

        fun prepareInstallWatchFace(
            dialId: String,
            rawBinSize: Int,
            isReplaceable: Boolean = true,
            transferFileSize: Int = rawBinSize
        ): SEWear = SEWear(
            id = SEFunctionId.PREPARE_INSTALL_WATCH_FACE,
            watchFace = SEWatchFace(
                prepareInfo = SEWatchFacePrepareInfo(
                    id = dialId,
                    targetFileSize = rawBinSize,
                    transferFileSize = transferFileSize,
                    isReplaceable = isReplaceable
                )
            )
        )
    }
}

private class ProtoWireWriter {
    private val buf = ByteArrayOutputStream()

    fun writeVarintField(fieldNumber: Int, value: Long) {
        writeRawVarint(((fieldNumber shl 3) or 0).toLong())
        writeRawVarint(value)
    }

    fun writeBytesField(fieldNumber: Int, bytes: ByteArray) {
        writeRawVarint(((fieldNumber shl 3) or 2).toLong())
        writeRawVarint(bytes.size.toLong())
        buf.write(bytes)
    }

    fun writeStringField(fieldNumber: Int, value: String) {
        writeBytesField(fieldNumber, value.toByteArray(StandardCharsets.UTF_8))
    }

    private fun writeRawVarint(initialValue: Long) {
        var v = initialValue
        while ((v and 0x7FL.inv()) != 0L) {
            buf.write(((v and 0x7FL) or 0x80L).toInt())
            v = v ushr 7
        }
        buf.write((v and 0x7FL).toInt())
    }

    fun toByteArray(): ByteArray = buf.toByteArray()
}

private class ProtoWireReader(private val data: ByteArray) {
    private var pos = 0

    data class Tag(val fieldNumber: Int, val wireType: Int)

    fun isAtEnd(): Boolean = pos >= data.size

    fun readTag(): Tag? {
        if (isAtEnd()) return null
        val raw = readVarint().toInt()
        val fieldNumber = raw ushr 3
        val wireType = raw and 0x07
        if (fieldNumber == 0) return null
        return Tag(fieldNumber, wireType)
    }

    fun readVarint(): Long {
        var result = 0L
        var shift = 0
        while (pos < data.size && shift < 64) {
            val b = data[pos++].toInt() and 0xFF
            result = result or ((b and 0x7F).toLong() shl shift)
            if ((b and 0x80) == 0) return result
            shift += 7
        }
        return result
    }

    fun readBytes(): ByteArray {
        val len = readVarint().toInt().coerceAtLeast(0)
        val end = (pos + len).coerceAtMost(data.size)
        val out = data.copyOfRange(pos, end)
        pos = end
        return out
    }

    fun readString(): String = String(readBytes(), StandardCharsets.UTF_8)

    fun skipField(wireType: Int) {
        when (wireType) {
            0 -> readVarint()
            1 -> pos = (pos + 8).coerceAtMost(data.size)
            2 -> {
                val len = readVarint().toInt().coerceAtLeast(0)
                pos = (pos + len).coerceAtMost(data.size)
            }
            5 -> pos = (pos + 4).coerceAtMost(data.size)
            else -> pos = data.size
        }
    }
}
