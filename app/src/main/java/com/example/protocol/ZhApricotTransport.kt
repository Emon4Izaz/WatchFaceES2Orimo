package com.example.protocol

import java.util.UUID
import java.util.zip.CRC32

/**
 * ZH Apricot (ZH_SDK_20250904_V2.2.2) transport constants, 6-byte control frames,
 * protobuf command framing (6f01/6f02), and large-file watchface framing (6f04).
 */
object ZhApricotTransport {

    // NOTE: Custom base UUID uses 00807f9b34fb (NOT standard Bluetooth SIG 00805f9b34fb)
    val SERVICE_UUID: UUID = UUID.fromString("16186f00-0000-1000-8000-00807f9b34fb")
    val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    val CHAR_CMD_RX_6F01: UUID = UUID.fromString("16186f01-0000-1000-8000-00807f9b34fb")
    val CHAR_CMD_TX_6F02: UUID = UUID.fromString("16186f02-0000-1000-8000-00807f9b34fb")
    val CHAR_ACTIVITY_6F03: UUID = UUID.fromString("16186f03-0000-1000-8000-00807f9b34fb")
    val CHAR_FILE_TX_6F04: UUID = UUID.fromString("16186f04-0000-1000-8000-00807f9b34fb")
    val CHAR_VOICE_6F05: UUID = UUID.fromString("16186f05-0000-1000-8000-00807f9b34fb")

    val ALL_NOTIFY_CHARS: List<UUID> = listOf(
        CHAR_CMD_RX_6F01,
        CHAR_CMD_TX_6F02,
        CHAR_ACTIVITY_6F03,
        CHAR_FILE_TX_6F04,
        CHAR_VOICE_6F05
    )

    // Official oraimo Watch ES 2 (OSW-810) custom photo dial IDs
    const val DIAL_ID_TOP_RIGHT = "00181101020010100200"
    const val DIAL_ID_BOTTOM_LEFT = "00181101020010200200"

    const val DEFAULT_ATT_MTU = 244
    const val REQUESTED_GATT_MTU = 247
    const val PIECE_TIMEOUT_MS = 20_000L
    const val BUSY_BACKOFF_MS = 3_000L
    const val INSTALL_RESULT_TIMEOUT_MS = 30_000L

    // Large file envelope types
    const val FILE_TYPE_WATCH_FACE: Byte = 0x10
    const val FILE_TYPE_LTO_AGPS: Byte = 0x01
    const val FILE_TYPE_AVATAR: Byte = 0x02
    const val FILE_TYPE_ESIM: Byte = 0x03
    const val FILE_TYPE_OTA: Byte = 0x20

    fun shortUuid(uuid: UUID): String = when (uuid) {
        CHAR_CMD_RX_6F01 -> "6f01"
        CHAR_CMD_TX_6F02 -> "6f02"
        CHAR_ACTIVITY_6F03 -> "6f03"
        CHAR_FILE_TX_6F04 -> "6f04"
        CHAR_VOICE_6F05 -> "6f05"
        SERVICE_UUID -> "6f00"
        else -> uuid.toString().take(8)
    }

    /**
     * Derive ATT payload MTU from watch's raw MTU response:
     * (rawMtu >= 23) ? rawMtu - 3 : 20.
     */
    fun effectiveMtu(rawMtu: Int): Int = if (rawMtu >= 23) rawMtu - 3 else 20

    data class TransferGeometry(
        val mtu: Int,
        val cmdPayloadMax: Int,
        val packetsPerPiece: Int,
        val firstPacketPayloadMax: Int,
        val nextPacketPayloadMax: Int,
        val bytesPerPiece: Int,
        val totalFramedBytes: Int,
        val totalPieces: Int
    ) {
        companion object {
            fun calculate(mtu: Int, totalFramedBytes: Int): TransferGeometry {
                val safeMtu = mtu.coerceAtLeast(20)
                val cmdMax = (safeMtu - 2).coerceAtLeast(1)
                val pktsPerPiece = (4000 / safeMtu).coerceAtLeast(1)
                val firstMax = (safeMtu - 6).coerceAtLeast(1)
                val nextMax = (safeMtu - 2).coerceAtLeast(1)
                val bytesPerPiece = (pktsPerPiece - 1) * nextMax + firstMax
                val totalPieces = if (totalFramedBytes <= 0) {
                    0
                } else {
                    (totalFramedBytes + bytesPerPiece - 1) / bytesPerPiece
                }
                return TransferGeometry(
                    mtu = safeMtu,
                    cmdPayloadMax = cmdMax,
                    packetsPerPiece = pktsPerPiece,
                    firstPacketPayloadMax = firstMax,
                    nextPacketPayloadMax = nextMax,
                    bytesPerPiece = bytesPerPiece,
                    totalFramedBytes = totalFramedBytes,
                    totalPieces = totalPieces
                )
            }
        }
    }

    sealed class ControlFrame {
        data class Start(val totalPackets: Int) : ControlFrame()
        data object Ready : ControlFrame()
        data object Ack : ControlFrame()
        data object Busy : ControlFrame()
        data object Idle : ControlFrame()
        data class Nack(val missingPacketIndex: Int) : ControlFrame()

        fun toBytes(): ByteArray = when (this) {
            is Start -> byteArrayOf(
                0x00, 0x00, 0x00, 0x00,
                (totalPackets and 0xFF).toByte(),
                ((totalPackets ushr 8) and 0xFF).toByte()
            )
            Ready -> byteArrayOf(0x00, 0x00, 0x01, 0x01, 0x00, 0x00)
            Ack -> byteArrayOf(0x00, 0x00, 0x01, 0x00, 0x00, 0x00)
            Busy -> byteArrayOf(0x00, 0x00, 0x01, 0x02, 0x00, 0x00)
            Idle -> byteArrayOf(0x00, 0x00, 0x01, 0x03, 0x00, 0x00)
            is Nack -> byteArrayOf(
                0x00, 0x00, 0x01, 0x05,
                (missingPacketIndex and 0xFF).toByte(),
                ((missingPacketIndex ushr 8) and 0xFF).toByte()
            )
        }

        fun label(): String = when (this) {
            is Start -> "START(pkts=$totalPackets)"
            Ready -> "READY"
            Ack -> "ACK"
            Busy -> "BUSY(wait 3s)"
            Idle -> "IDLE"
            is Nack -> "NACK(resend pkt #$missingPacketIndex)"
        }

        companion object {
            fun parse(data: ByteArray): ControlFrame? {
                if (data.size != 6) return null
                if (data[0] != 0x00.toByte() || data[1] != 0x00.toByte()) return null
                val b2 = data[2].toInt() and 0xFF
                val b3 = data[3].toInt() and 0xFF
                val argLo = data[4].toInt() and 0xFF
                val argHi = data[5].toInt() and 0xFF
                val arg = argLo or (argHi shl 8)
                return when {
                    b2 == 0x00 && b3 == 0x00 -> Start(arg)
                    b2 == 0x01 && b3 == 0x01 -> Ready
                    b2 == 0x01 && b3 == 0x00 -> Ack
                    b2 == 0x01 && b3 == 0x02 -> Busy
                    b2 == 0x01 && b3 == 0x03 -> Idle
                    b2 == 0x01 && b3 == 0x05 -> Nack(arg)
                    else -> null
                }
            }
        }
    }

    /**
     * Split serialized SEWear protobuf bytes into 1-based command packets for 6f02:
     * <i_lo> <i_hi> <chunk_bytes> where chunk <= (mtu - 2).
     */
    fun splitCommandPackets(protoBytes: ByteArray, mtu: Int): List<ByteArray> {
        val chunkMax = (mtu - 2).coerceAtLeast(1)
        if (protoBytes.isEmpty()) {
            return listOf(byteArrayOf(0x01, 0x00))
        }
        val packets = mutableListOf<ByteArray>()
        var offset = 0
        var pktIdx = 1
        while (offset < protoBytes.size) {
            val len = minOf(chunkMax, protoBytes.size - offset)
            val pkt = ByteArray(2 + len)
            pkt[0] = (pktIdx and 0xFF).toByte()
            pkt[1] = ((pktIdx ushr 8) and 0xFF).toByte()
            System.arraycopy(protoBytes, offset, pkt, 2, len)
            packets.add(pkt)
            offset += len
            pktIdx++
        }
        return packets
    }

    /**
     * Reassembles 1-based command packets received on 6f01.
     */
    class CommandRxReassembler {
        private var expectedPackets: Int = 0
        private val received = mutableMapOf<Int, ByteArray>()

        val isActive: Boolean get() = expectedPackets > 0

        fun begin(totalPackets: Int) {
            expectedPackets = totalPackets
            received.clear()
        }

        fun reset() {
            expectedPackets = 0
            received.clear()
        }

        /**
         * Feed a numbered packet (<idx_lo> <idx_hi> <payload>).
         * Returns the packet index (1-based) if valid, or null.
         */
        fun addPacket(packet: ByteArray): Int? {
            if (packet.size < 2 || expectedPackets <= 0) return null
            val idx = (packet[0].toInt() and 0xFF) or ((packet[1].toInt() and 0xFF) shl 8)
            if (idx !in 1..expectedPackets) return null
            received[idx] = packet.copyOfRange(2, packet.size)
            return idx
        }

        fun firstMissingPacket(): Int? {
            for (i in 1..expectedPackets) {
                if (!received.containsKey(i)) return i
            }
            return null
        }

        fun isComplete(): Boolean = expectedPackets > 0 && received.size == expectedPackets

        fun assemble(): ByteArray {
            val totalSize = (1..expectedPackets).sumOf { received[it]?.size ?: 0 }
            val out = ByteArray(totalSize)
            var cursor = 0
            for (i in 1..expectedPackets) {
                val chunk = received[i] ?: continue
                System.arraycopy(chunk, 0, out, cursor, chunk.size)
                cursor += chunk.size
            }
            return out
        }
    }

    /**
     * Wrap raw .bin bytes in the 26-byte ZH Apricot Large File / Watchface envelope:
     * [0]=0x00, [1]=fileType(0x10), [2..17]=16 zero bytes, [18..21]=len (u32 LE),
     * [22..22+len-1]=rawFileBytes, [22+len..25+len]=IEEE 802.3 CRC-32 (u32 LE) over [0..22+len-1].
     */
    fun wrapLargeFileEnvelope(
        rawFileBytes: ByteArray,
        fileType: Byte = FILE_TYPE_WATCH_FACE
    ): ByteArray {
        val len = rawFileBytes.size
        val framed = ByteArray(len + 26)
        framed[0] = 0x00
        framed[1] = fileType
        // Bytes 2..17 remain 0x00
        writeU32Le(framed, 18, len.toLong() and 0xFFFFFFFFL)
        System.arraycopy(rawFileBytes, 0, framed, 22, len)

        val crc = ieeeCrc32(framed, 0, 22 + len)
        writeU32Le(framed, 22 + len, crc)
        return framed
    }

    /**
     * Standard IEEE 802.3 CRC-32 (reflected poly 0xEDB88320, init 0xFFFFFFFF, final XOR 0xFFFFFFFF).
     */
    fun ieeeCrc32(data: ByteArray, offset: Int = 0, length: Int = data.size): Long {
        val crc32 = CRC32()
        crc32.update(data, offset, length)
        return crc32.value and 0xFFFFFFFFL
    }

    /**
     * Slice one piece (1-based [pieceIdx]) of [framedFile] into 6f04 packets:
     * - Packet 1 (6B header): 01 00 <totalPieces_lo> <totalPieces_hi> <pieceIdx_lo> <pieceIdx_hi> <payload up to mtu-6>
     * - Packets 2..M (2B header): <pktIdx_lo> <pktIdx_hi> <payload up to mtu-2>
     */
    fun buildFilePiecePackets(
        framedFile: ByteArray,
        pieceIdx: Int,
        geometry: TransferGeometry
    ): List<ByteArray> {
        require(pieceIdx in 1..geometry.totalPieces) {
            "pieceIdx $pieceIdx out of 1..${geometry.totalPieces}"
        }
        val pieceStart = (pieceIdx - 1) * geometry.bytesPerPiece
        val pieceEnd = minOf(pieceStart + geometry.bytesPerPiece, framedFile.size)
        val packets = mutableListOf<ByteArray>()

        var cursor = pieceStart
        var pktIdx = 1
        while (cursor < pieceEnd) {
            if (pktIdx == 1) {
                val payloadLen = minOf(geometry.firstPacketPayloadMax, pieceEnd - cursor)
                val pkt = ByteArray(6 + payloadLen)
                pkt[0] = 0x01
                pkt[1] = 0x00
                pkt[2] = (geometry.totalPieces and 0xFF).toByte()
                pkt[3] = ((geometry.totalPieces ushr 8) and 0xFF).toByte()
                pkt[4] = (pieceIdx and 0xFF).toByte()
                pkt[5] = ((pieceIdx ushr 8) and 0xFF).toByte()
                System.arraycopy(framedFile, cursor, pkt, 6, payloadLen)
                packets.add(pkt)
                cursor += payloadLen
            } else {
                val payloadLen = minOf(geometry.nextPacketPayloadMax, pieceEnd - cursor)
                val pkt = ByteArray(2 + payloadLen)
                pkt[0] = (pktIdx and 0xFF).toByte()
                pkt[1] = ((pktIdx ushr 8) and 0xFF).toByte()
                System.arraycopy(framedFile, cursor, pkt, 2, payloadLen)
                packets.add(pkt)
                cursor += payloadLen
            }
            pktIdx++
        }
        return packets
    }

    fun writeU32Le(dst: ByteArray, offset: Int, value: Long) {
        dst[offset] = (value and 0xFF).toByte()
        dst[offset + 1] = ((value ushr 8) and 0xFF).toByte()
        dst[offset + 2] = ((value ushr 16) and 0xFF).toByte()
        dst[offset + 3] = ((value ushr 24) and 0xFF).toByte()
    }

    fun readU32Le(src: ByteArray, offset: Int): Long {
        return (src[offset].toLong() and 0xFF) or
            ((src[offset + 1].toLong() and 0xFF) shl 8) or
            ((src[offset + 2].toLong() and 0xFF) shl 16) or
            ((src[offset + 3].toLong() and 0xFF) shl 24)
    }

    fun formatHex(bytes: ByteArray, maxBytes: Int = 24): String {
        val count = minOf(bytes.size, maxBytes)
        val sb = StringBuilder(count * 3 + 8)
        for (i in 0 until count) {
            if (i > 0) sb.append(' ')
            sb.append(String.format("%02X", bytes[i].toInt() and 0xFF))
        }
        if (bytes.size > maxBytes) {
            sb.append(" …(+").append(bytes.size - maxBytes).append("B)")
        }
        return sb.toString()
    }
}
