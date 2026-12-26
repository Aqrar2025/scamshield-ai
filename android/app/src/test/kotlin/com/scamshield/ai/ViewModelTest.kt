package com.scamshield.ai

import com.scamshield.ai.data.*
import com.scamshield.ai.ui.components.merge
import com.scamshield.ai.ui.screens.HistoryViewModel
import com.scamshield.ai.ui.screens.AuthStep
import com.scamshield.ai.ui.screens.AuthViewModel
import com.scamshield.ai.ui.screens.ScanViewModel
import com.scamshield.ai.data.remote.ApiProvider
import com.scamshield.engine.Analyzer
import com.scamshield.engine.Highlight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.*
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.*
import org.junit.Assert.*
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelTest {
    @Before fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun reset() = Dispatchers.resetMain()

    @Test fun inputTypeIsDetected() { for ((t, k) in mapOf("https://a.com/x" to ScanType.URL, "maybank2u-my.top" to ScanType.URL, "+60 12-345 6789" to ScanType.PHONE, "012-3456789" to ScanType.PHONE, "Hi mum" to ScanType.MESSAGE, "Klik https://a.com sekarang" to ScanType.MESSAGE, "482913" to ScanType.MESSAGE)) assertEquals(t, k, ScanViewModel.detect(t)) }
    @Test fun overlappingHighlightsMerge() = assertEquals(listOf(0 to 8, 10 to 12), merge(listOf(Highlight(3, 8, "b"), Highlight(0, 5, "a"), Highlight(10, 12, "c"))))

    @Test fun historySearchAndDelete() = runBlocking {
        val repo = ScanRepository(FakeScanDao(), FakeAlertDao(), FakeCrypto(), FakeStore(Settings(autoSave = true)), FakeRemote { _, _ -> throw IOException() }, Analyzer()); val vm = HistoryViewModel(repo, Analyzer())
        val a = repo.analyze(ScanType.MESSAGE, "Hello mum"); repo.analyze(ScanType.PHONE, "0123456789")
        withTimeout(10_000) { vm.state.first { it.total == 2 }; vm.query("mum"); assertEquals(a.id, vm.state.first { it.query == "mum" && it.items.size == 1 }.items.single().id); vm.query(""); vm.delete(a.id); vm.state.first { it.total == 1 }; vm.deleteAll(); vm.state.first { it.total == 0 } }; Unit
    }

    @Test fun signInValidatesThenStoresSession() = runBlocking {
        MockWebServer().use { s ->
            s.enqueue(MockResponse().setResponseCode(401).setBody("{}")); s.enqueue(MockResponse().setHeader("Content-Type", "application/json").setBody("""{"access_token":"A","refresh_token":"R","email_verified":true,"display_name":"Aina"}"""))
            val store = FakeStore(Settings(cloudUrl = s.url("/").toString())); val vm = AuthViewModel(AccountRepository(ApiProvider(store), store), store)
            vm.edit { it.copy(email = "nope", password = "x") }; vm.submit(); withTimeout(10_000) { assertEquals(R.string.ae_email, vm.state.first { it.error != null }.error) }; assertEquals(0, s.requestCount)
            vm.edit { it.copy(email = "a@b.my", password = "wrong") }; vm.submit(); withTimeout(10_000) { assertEquals(R.string.ae_login, vm.state.first { it.error != null }.error) }
            vm.submit(); withTimeout(10_000) { vm.state.first { it.done } }; assertEquals("A", store.session.value!!.access); assertEquals(AuthStep.LOGIN, vm.state.value.step)
        }
    }

    @Test fun expiredTokenIsRefreshedOnce() = runBlocking {
        MockWebServer().use { s ->
            s.dispatcher = object : Dispatcher() { override fun dispatch(r: RecordedRequest) = when {
                r.path!!.endsWith("/refresh") -> MockResponse().setHeader("Content-Type", "application/json").setBody("""{"access_token":"new","refresh_token":"R2","email_verified":true}""")
                r.getHeader("Authorization") == "Bearer new" -> MockResponse().setHeader("Content-Type", "application/json").setBody("""{"message":"ok"}"""); else -> MockResponse().setResponseCode(401) } }
            val store = FakeStore().apply { session.value = Session("a@b.my", "Aina", "old", "R1", true) }
            assertEquals("ok", ApiProvider(store).authed(s.url("/").toString()).deleteScans().message); assertEquals("new", store.session.value!!.access); assertEquals("R2", store.session.value!!.refresh); assertEquals("Aina", store.session.value!!.name)
        }
    }
    @Test fun addressesAreNormalised() { val a = ApiProvider(FakeStore()); assertEquals("https://pi.local/", a.normalise("pi.local")); assertEquals("http://10.0.2.2:8000/", a.normalise(" http://10.0.2.2:8000 ")); assertNull(a.normalise("")); assertNull(a.normalise("ht!tp://")) }
}
