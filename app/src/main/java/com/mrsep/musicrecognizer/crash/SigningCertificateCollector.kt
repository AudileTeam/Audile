package com.mrsep.musicrecognizer.crash

import android.content.Context
import android.util.Log
import com.google.auto.service.AutoService
import org.acra.builder.ReportBuilder
import org.acra.collector.Collector
import org.acra.config.CoreConfiguration
import org.acra.data.CrashReportData

@AutoService(Collector::class)
class SigningCertificateCollector : Collector {

    override fun collect(
        context: Context,
        config: CoreConfiguration,
        reportBuilder: ReportBuilder,
        crashReportData: CrashReportData,
    ) {
        try {
            val certificate = SigningCertificate.read(context)
            crashReportData.put(KEY_SIGNING_CERT_SHA256, certificate.sha256)
            crashReportData.put(KEY_DISTRIBUTION, certificate.distribution)
        } catch (e: Exception) {
            Log.e("ACRA-SigningCertificateCollector", "Failed to get signing certificate", e)
        }
    }

    companion object {
        const val KEY_SIGNING_CERT_SHA256 = "SIGNING_CERT_SHA256"
        const val KEY_DISTRIBUTION = "DISTRIBUTION"
    }
}
