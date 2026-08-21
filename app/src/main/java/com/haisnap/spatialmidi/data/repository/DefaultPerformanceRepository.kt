package com.haisnap.spatialmidi.data.repository

import com.haisnap.spatialmidi.domain.model.DrumPad
import com.haisnap.spatialmidi.domain.model.InstrumentId
import com.haisnap.spatialmidi.domain.model.InstrumentPreset

class DefaultPerformanceRepository : PerformanceRepository {
    override fun instruments(): List<InstrumentPreset> = listOf(
        InstrumentPreset(InstrumentId.STUDIO_GRAND, "Studio Grand", "明亮钢琴"),
        InstrumentPreset(InstrumentId.FELT_KEYS, "Felt Keys", "柔和钢琴"),
        InstrumentPreset(InstrumentId.ELECTRIC_73, "Electric 73", "电钢琴"),
        InstrumentPreset(InstrumentId.DRAWBAR_888, "Drawbar 888", "风琴"),
        InstrumentPreset(InstrumentId.MIDNIGHT_BASS, "Midnight Bass", "合成贝斯"),
        InstrumentPreset(InstrumentId.GLASS_BELL, "Glass Bell", "钟琴"),
    )

    override fun drums(): List<DrumPad> = listOf(
        DrumPad(0, "底鼓", "KICK"),
        DrumPad(1, "军鼓", "SNARE"),
        DrumPad(2, "闭镲", "CLOSED HAT"),
        DrumPad(3, "开镲", "OPEN HAT"),
        DrumPad(4, "拍手", "CLAP"),
        DrumPad(5, "叮叮镲", "RIDE"),
        DrumPad(6, "低音鼓", "LOW TOM"),
        DrumPad(7, "高音鼓", "HIGH TOM"),
    )
}
