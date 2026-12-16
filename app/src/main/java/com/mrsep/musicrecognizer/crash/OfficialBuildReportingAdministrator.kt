package com.mrsep.musicrecognizer.crash

import android.content.Context
import android.util.Log
import com.google.auto.service.AutoService
import org.acra.builder.ReportBuilder
import org.acra.config.CoreConfiguration
import org.acra.config.ReportingAdministrator

@AutoService(ReportingAdministrator::class)
class OfficialBuildReportingAdministrator : ReportingAdministrator {

    override fun shouldStartCollecting(
        context: Context,
        config: CoreConfiguration,
        reportBuilder: ReportBuilder,
    ): Boolean {
        return try {
            val certificate = SigningCertificate.read(context)
            if (!certificate.isOfficial) {
                Log.w(TAG, "ACRA skipped, signing cert sha256=${certificate.sha256}")
            }
            certificate.isOfficial
        } catch (e: Exception) {
            Log.w(TAG, "ACRA skipped, failed to read signing certificate", e)
            false
        }
    }

    companion object {
        private const val TAG = "ACRA-FORK-PROTECTION"
    }
}
