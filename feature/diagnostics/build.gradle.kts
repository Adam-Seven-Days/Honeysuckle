plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// compileSdk / minSdk / Java & Kotlin 目标:见根工程版本基线
android {
    namespace = "com.videobrowsing.honeysuckle.feature.diagnostics"

    buildFeatures {
        compose = true
    }
}

dependencies {
    // 播放诊断:读详情与原始 playurl、按本机设置预演选轨、探测 CDN 与解码器。
    // 选轨规则与解码探测直接复用线上两处实现,诊断页不另抄一份策略。
    implementation(project(":core:designsystem"))
    implementation(project(":core:common"))
    implementation(project(":core:model"))
    implementation(project(":core:data"))
    implementation(project(":core:datastore"))
    implementation(project(":core:player"))
    // 报告只展示 CDN host,解析 URL 用 OkHttp 的 HttpUrl
    implementation(project(":core:network"))

    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    testImplementation(kotlin("test-junit"))
}
