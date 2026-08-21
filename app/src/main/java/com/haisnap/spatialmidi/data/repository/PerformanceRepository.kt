package com.haisnap.spatialmidi.data.repository

import com.haisnap.spatialmidi.domain.model.DrumPad
import com.haisnap.spatialmidi.domain.model.InstrumentPreset

interface PerformanceRepository {
    fun instruments(): List<InstrumentPreset>
    fun drums(): List<DrumPad>
}
