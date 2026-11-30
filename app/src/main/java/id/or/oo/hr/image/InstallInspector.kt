package id.or.oo.hr.image

import id.or.oo.pr.session.DistroCommand
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener

internal enum class InstallState { Ready, Busy, Interrupted, Absent }

internal data class InstallObservation(val state: InstallState, val source: String?, val manifestDigest: String?)

internal class InstallInspector(private val command: DistroCommand) {
    suspend fun inspect(alias: String): InstallObservation {
        var response: String? = null
        var extraOutput = false
        val exitCode = try {
            command.run(listOf("inspect-install", alias, "--json")) { line ->
                if (line.isNotBlank()) {
                    if (response == null) response = line else extraOutput = true
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            error("Could not run install inspection.")
        }
        currentCoroutineContext().ensureActive()
        check(!extraOutput) { INVALID_RESPONSE }
        val output = response ?: error(if (exitCode == 0) INVALID_RESPONSE else "Install inspection exited with $exitCode.")
        val record = try {
            val json = JSONTokener(output)
            val value = json.nextValue() as? JSONObject ?: error(INVALID_RESPONSE)
            check(json.nextClean() == '\u0000') { INVALID_RESPONSE }
            value
        } catch (_: JSONException) {
            error(INVALID_RESPONSE)
        }
        check(record.opt("schema") == 1) { INVALID_RESPONSE }
        if (exitCode != 0) {
            val code = record.optJSONObject("error")?.opt("code")
            if (code == "INVALID_ALIAS" || code == "INSTALL_INSPECTION_FAILED") {
                error("Install inspection failed ($code).")
            }
            error("Install inspection exited with $exitCode.")
        }
        check(!record.has("error") && record.opt("alias") == alias) { INVALID_RESPONSE }
        val stateValue = record.opt("state")
        val state = when {
            stateValue == "ready" -> InstallState.Ready
            stateValue == "busy" -> InstallState.Busy
            stateValue == "interrupted" -> InstallState.Interrupted
            stateValue == "absent" -> InstallState.Absent
            else -> error(INVALID_RESPONSE)
        }
        val sourceValue = record.opt("source")
        val source = if (sourceValue == null || sourceValue === JSONObject.NULL) {
            null
        } else {
            check(sourceValue is String && (sourceValue == "oci" || sourceValue == "legacy")) { INVALID_RESPONSE }
            sourceValue
        }
        check((state == InstallState.Absent) == (source == null)) { INVALID_RESPONSE }
        val provenance = record.opt("provenance")
        val manifestDigest = if (provenance == null || provenance === JSONObject.NULL) {
            null
        } else {
            check(provenance is JSONObject) { INVALID_RESPONSE }
            (provenance.opt("manifest_digest") as? String)
                ?.takeIf(SHA256::matches) ?: error(INVALID_RESPONSE)
        }
        return InstallObservation(state, source, manifestDigest)
    }

    private companion object {
        const val INVALID_RESPONSE = "Invalid install inspection response."
        val SHA256 = Regex("sha256:[0-9a-f]{64}")
    }
}
