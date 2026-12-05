package blbl.cat3399.core.api.video

internal object RegionTid {
    private val legacyTidToRankRid: Map<Int, Int> =
        mapOf(
            1 to 1005,
            3 to 1003,
            129 to 1004,
            4 to 1008,
            36 to 1010,
            188 to 1012,
            234 to 1018,
            223 to 1013,
            211 to 1020,
            217 to 1024,
            119 to 1007,
            155 to 1014,
            5 to 1002,
            181 to 1001,
        )

    val rankRidToLegacyTid: Map<Int, Int> = legacyTidToRankRid.entries.associate { (tid, rid) -> rid to tid }

    fun rankRidForLegacyTid(tid: Int): Int? = legacyTidToRankRid[tid]
}
