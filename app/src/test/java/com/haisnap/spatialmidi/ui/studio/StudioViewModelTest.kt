package com.haisnap.spatialmidi.ui.studio

import com.haisnap.spatialmidi.data.repository.DefaultPerformanceRepository
import com.haisnap.spatialmidi.domain.usecase.ResolveMidiNoteUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StudioViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private var now = 1_000L

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial state loads six instruments and eight drums`() {
        val viewModel = createViewModel()

        assertEquals(6, viewModel.state.value.instruments.size)
        assertEquals(8, viewModel.state.value.drums.size)
        assertEquals(112, viewModel.state.value.bpm)
        assertFalse(viewModel.state.value.takeReady)
    }

    @Test
    fun `volume and bpm stay within supported boundaries`() {
        val viewModel = createViewModel()

        viewModel.onEvent(StudioEvent.SetVolume(2f))
        viewModel.onEvent(StudioEvent.SetBpm(12))

        assertEquals(1f, viewModel.state.value.volume)
        assertEquals(40, viewModel.state.value.bpm)
    }

    @Test
    fun `audio engine errors are visible in the studio status`() {
        val viewModel = createViewModel()

        viewModel.onEvent(StudioEvent.AudioError("输出初始化失败"))

        assertEquals("音频错误：输出初始化失败", viewModel.state.value.statusMessage)
    }

    @Test
    fun `octave transpose clamps at plus and minus two octaves`() {
        val viewModel = createViewModel()

        repeat(5) { viewModel.onEvent(StudioEvent.ChangeOctave(1)) }
        assertEquals(24, viewModel.state.value.transpose)

        repeat(8) { viewModel.onEvent(StudioEvent.ChangeOctave(-1)) }
        assertEquals(-24, viewModel.state.value.transpose)
    }

    @Test
    fun `recording captures note and drum events then becomes playable`() = runTest(dispatcher) {
        val viewModel = createViewModel()

        viewModel.onEvent(StudioEvent.ToggleRecording)
        now = 1_180L
        viewModel.onEvent(StudioEvent.PlayNote(60))
        now = 1_420L
        viewModel.onEvent(StudioEvent.TriggerDrum(0))
        now = 1_700L
        viewModel.onEvent(StudioEvent.ToggleRecording)

        assertFalse(viewModel.state.value.isRecording)
        assertTrue(viewModel.state.value.takeReady)
        assertEquals(2, viewModel.state.value.takeCount)
        assertEquals(700L, viewModel.state.value.takeDurationMs)
    }

    private fun createViewModel() = StudioViewModel(
        repository = DefaultPerformanceRepository(),
        resolveMidiNote = ResolveMidiNoteUseCase(),
        clock = { now },
    )
}
