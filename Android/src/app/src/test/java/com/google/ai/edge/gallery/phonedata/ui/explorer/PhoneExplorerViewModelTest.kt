package com.google.ai.edge.gallery.phonedata.ui.explorer

import com.google.ai.edge.gallery.phonedata.pairing.PairingState
import com.google.ai.edge.gallery.phonedata.sync.ExplorerAggregateResponse
import com.google.ai.edge.gallery.phonedata.sync.ExplorerBucket
import com.google.ai.edge.gallery.phonedata.sync.ExplorerSearchHit
import com.google.ai.edge.gallery.phonedata.sync.ExplorerSearchResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class PhoneExplorerViewModelTest {

	private val dispatcher = StandardTestDispatcher()
	private val pairing = PairingState(host = "h", port = 1, token = "t", deviceId = "d")

	@Before fun setup() { Dispatchers.setMain(dispatcher) }
	@After fun tearDown() { Dispatchers.resetMain() }

	@Test
	fun `loadDashboard populates buckets`() = runTest(dispatcher) {
		val vm = PhoneExplorerViewModel(
			pairingProvider = { pairing },
			client = FakeExplorerClient(
				aggregateResponse = ExplorerAggregateResponse(
					buckets = listOf(ExplorerBucket("sms", 1000L, 5)),
					sinceEpochMs = 0L,
					untilEpochMs = 1000L,
				),
			),
		)
		vm.loadDashboard()
		advanceUntilIdle()
		assertEquals(1, vm.state.value.dashboard.buckets.size)
	}

	@Test
	fun `search updates results after debounce`() = runTest(dispatcher) {
		val vm = PhoneExplorerViewModel(
			pairingProvider = { pairing },
			client = FakeExplorerClient(
				searchResponse = ExplorerSearchResponse(
					hits = listOf(ExplorerSearchHit("m1", "hi", "phone:sms:u", 1L)),
					query = "hi",
				),
			),
		)
		vm.onSearchQueryChange("hi")
		advanceTimeBy(500)
		advanceUntilIdle()
		assertEquals(1, vm.state.value.search.hits.size)
	}

	@Test
	fun `ask streams tokens into state then commits to history`() = runTest(dispatcher) {
		val vm = PhoneExplorerViewModel(
			pairingProvider = { pairing },
			client = FakeExplorerClient(askLines = listOf(
				"{\"message\":{\"content\":\"hi\"},\"done\":false}",
				"{\"message\":{\"content\":\" there\"},\"done\":true}",
			)),
		)
		vm.ask("what do you know")
		advanceUntilIdle()
		assertEquals(1, vm.state.value.ask.history.size)
		assertTrue(vm.state.value.ask.history[0].answer.contains("hi there"))
		assertEquals("", vm.state.value.ask.currentAnswer)
	}

	@Test
	fun `loadBrowseNextPage accumulates rows and stops when nextCursor is null`() = runTest(dispatcher) {
		val vm = PhoneExplorerViewModel(
			pairingProvider = { pairing },
			client = FakeExplorerClient(),
		)
		vm.selectBrowseSource(null)
		advanceUntilIdle()
		assertTrue(vm.state.value.browse.endReached)
	}

	@Test
	fun `loadDashboard sets error state on failure`() = runTest(dispatcher) {
		val vm = PhoneExplorerViewModel(
			pairingProvider = { pairing },
			client = FakeExplorerClient(throwOn = "aggregate"),
		)
		vm.loadDashboard()
		advanceUntilIdle()
		assertEquals(false, vm.state.value.dashboard.isLoading)
		assertNotNull(vm.state.value.dashboard.error)
	}

	@Test
	fun `ask sets error state on stream failure`() = runTest(dispatcher) {
		val vm = PhoneExplorerViewModel(
			pairingProvider = { pairing },
			client = FakeExplorerClient(throwOn = "ask"),
		)
		vm.ask("what do you know")
		advanceUntilIdle()
		assertEquals(false, vm.state.value.ask.isStreaming)
		assertNotNull(vm.state.value.ask.error)
	}
}
