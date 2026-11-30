package id.or.oo.hr.image

import id.or.oo.pr.session.DistroCommand
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class InstallInspectorTest {
    private val alias = "hermes-v2"

    @Test
    fun absentHasNoSourceOrDigest() = runBlocking {
        val observation = reply(0, """{"schema":1,"alias":"$alias","state":"absent","source":null,"provenance":null}""")
            .inspect(alias)

        assertEquals(InstallState.Absent, observation.state)
        assertNull(observation.source)
        assertNull(observation.manifestDigest)
    }

    @Test
    fun readyCanDescribeALegacyInstall() = runBlocking {
        val observation = reply(0, """{"schema":1,"alias":"$alias","state":"ready","source":"legacy","provenance":null}""")
            .inspect(alias)

        assertEquals(InstallState.Ready, observation.state)
        assertEquals("legacy", observation.source)
        assertNull(observation.manifestDigest)
    }

    @Test
    fun typedErrorsUseTheStableErrorCode() {
        val inspector = reply(1, """{"schema":1,"error":{"code":"INVALID_ALIAS"}}""")

        val error = assertThrows(IllegalStateException::class.java) { runBlocking { inspector.inspect(alias) } }
        assertEquals("Install inspection failed (INVALID_ALIAS).", error.message)
    }

    @Test
    fun transportErrorsDoNotEchoExceptionText() {
        val inspector = InstallInspector(DistroCommand { _, _ -> throw IllegalArgumentException("private output") })

        val error = assertThrows(IllegalStateException::class.java) { runBlocking { inspector.inspect(alias) } }
        assertEquals("Could not run install inspection.", error.message)
    }

    @Test
    fun cancellationIsPropagated() {
        val cancelled = CancellationException("cancelled")
        val inspector = InstallInspector(DistroCommand { _, _ -> throw cancelled })

        val error = assertThrows(CancellationException::class.java) { runBlocking { inspector.inspect(alias) } }
        assertEquals(cancelled.message, error.message)
    }

    private fun reply(exitCode: Int, line: String) = InstallInspector(DistroCommand { args, onLine ->
        assertEquals(listOf("inspect-install", alias, "--json"), args)
        onLine(line)
        exitCode
    })
}
