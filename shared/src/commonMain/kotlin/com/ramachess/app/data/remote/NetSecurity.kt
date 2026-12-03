package com.ramachess.app.data.remote

import okhttp3.CertificatePinner

object NetSecurity { val pinner: CertificatePinner = CertificatePinner.Builder().build() }
