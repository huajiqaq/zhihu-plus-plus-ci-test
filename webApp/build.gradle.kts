/*
 * Zhihu++ - Free & Ad-Free Zhihu client for all platforms.
 * Copyright (C) 2024-2026, zly2006 <i@zly2006.me>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation (version 3 only).
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.targets.js.webpack.KotlinWebpack
import org.jetbrains.kotlin.gradle.targets.js.webpack.KotlinWebpackConfig
import org.jetbrains.kotlin.gradle.targets.js.webpack.WebpackDevtool

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.plugin.compose)
    alias(libs.plugins.compose)
    id("com.mikepenz.aboutlibraries.plugin")
    alias(libs.plugins.ktlint)
}

val webLicenseDirectory = layout.buildDirectory.dir("generated/aboutLibraries")
val prepareWebBridge =
    tasks.register<Sync>("prepareWebBridge") {
        from(rootProject.layout.projectDirectory.dir("misc/zhihu-web-bridge")) { include("*.user.js") }
        from(rootProject.layout.projectDirectory.file("LICENSE"))
        from(rootProject.layout.projectDirectory.file("shared-domain/src/commonMain/resources/article_export_template.html"))
        into(layout.buildDirectory.dir("generated/web-bridge"))
    }

aboutLibraries {
    collect {
        all = true
    }
    export {
        outputFile = webLicenseDirectory.map { it.file("aboutlibraries.json") }
    }
}

kotlin {
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser {
            commonWebpackConfig {
                outputFileName = "zhihu.js"
                devServer =
                    (devServer ?: KotlinWebpackConfig.DevServer()).apply {
                        port = 8080
                        open = false
                    }
            }
        }
        binaries.executable()
        aboutLibraries.collect.filterVariants =
            compilations.named("main").map {
                setOf(it.compileDependencyConfigurationName)
            }
    }
    sourceSets.wasmJsMain {
        resources.srcDir(tasks.named("exportLibraryDefinitions").map { webLicenseDirectory.get() })
        resources.srcDir(prepareWebBridge)
        dependencies {
            implementation(projects.shared)
            implementation(libs.jb.compose.ui)
        }
    }
}

val productionWebpack =
    tasks.named<KotlinWebpack>("wasmJsBrowserProductionWebpack") {
        devtool = WebpackDevtool.HIDDEN_SOURCE_MAP
        webpackConfigApplier { outputFileName = "zhihu.[contenthash].js" }
    }
tasks.named<Sync>("wasmJsBrowserDistribution") {
    val productionBundleName =
        productionWebpack.flatMap { it.outputDirectory }.map { directory ->
            directory.asFile.listFiles().orEmpty().single { it.name.matches(Regex("zhihu\\.[a-f0-9]+\\.js")) }.name
        }
    val productionBuildId = productionBundleName.map { it.removePrefix("zhihu.").removeSuffix(".js") }
    inputs.property("webBuildId", productionBuildId)
    // 调试映射留在 kotlin-webpack / compileSync 中，不随静态站点发布；完整许可证仍分发。
    exclude("**/*.map")
    filteringCharset = "UTF-8"
    from(layout.projectDirectory.file("src/wasmJsMain/productionResources/web-version.json")) {
        filter { it.replace("@WEB_BUILD_ID@", productionBuildId.get()) }
    }
    filesMatching("index.html") {
        val bundleName = productionBundleName.get()
        val buildId = productionBuildId.get()
        filter {
            it.replace("src=\"zhihu.js\"", "src=\"$bundleName\"")
                .replace("name=\"zhihu-build-id\" content=\"development\"", "name=\"zhihu-build-id\" content=\"$buildId\"")
        }
    }
}
