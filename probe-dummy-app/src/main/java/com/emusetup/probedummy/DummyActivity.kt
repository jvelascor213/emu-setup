package com.emusetup.probedummy

import android.app.Activity
import android.os.Bundle
import android.widget.TextView

class DummyActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pkgInfo = packageManager.getPackageInfo(packageName, 0)
        val tv = TextView(this).apply {
            text = "EmuSetup Probe Dummy\npackage: $packageName\nversionName: ${pkgInfo.versionName}\nversionCode: ${pkgInfo.longVersionCode}"
            setPadding(48, 48, 48, 48)
            textSize = 18f
        }
        setContentView(tv)
    }
}
