package dev.shoreninth.rine.transfer.lch

/**
 * Compatibility key used by XiaoXing backup archives that do not ask the user
 * to choose a password. The bytes are stored obfuscated to keep the key out of
 * plain-text searches and logs.
 */
internal object LchDefaultKey {
    private const val MASK = 0xA7
    private val encoded = intArrayOf(
        0xE2, 0xD2, 0xEE, 0xE3, 0xCB, 0xF9, 0xE1, 0xE1,
        0xD4, 0x95, 0x9E, 0xDF, 0x96, 0xD4, 0xD0, 0xE7
    )

    fun copyPassword(): CharArray = CharArray(encoded.size) { index ->
        (encoded[index] xor MASK).toChar()
    }
}
