@file:Suppress("UnstableApiUsage")

import com.google.protobuf.gradle.id

plugins {
    alias(libs.plugins.agp.app)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.lsplugin.apksign)
    alias(libs.plugins.protobuf)
    id("kotlin-parcelize")
}

private val compileSdkInt = rootProject.extra["androidCompileSdkVersion"] as Int
private val compileSdkMinor = rootProject.extra["androidCompileSdkVersionMinor"] as Int
private val ndkVer = rootProject.extra["androidCompileNdkVersion"] as String
private val buildToolsVer = rootProject.extra["androidBuildToolsVersion"] as String
private val minSdkInt = rootProject.extra["androidMinSdkVersion"] as Int
private val targetSdkInt = rootProject.extra["androidTargetSdkVersion"] as Int
private val javaSource = rootProject.extra["androidSourceCompatibility"] as JavaVersion
private val javaTarget = rootProject.extra["androidTargetCompatibility"] as JavaVersion
private val appVersionCode = rootProject.extra["managerVersionCode"] as Int
private val appVersionName = rootProject.extra["managerVersionName"] as String

private val isPrBuild = project.findProperty("IS_PR_BUILD")?.toString()?.toBoolean() ?: false
private val managerPackageName = project.findProperty("KSU_PACKAGE_NAME")?.toString()
    ?: if (isPrBuild) "com.ludo.king.pr" else "com.ludo.king"
private val managerName = project.findProperty("KSU_NAME")?.toString()
    ?: if (isPrBuild) "Ludo King PR" else "Ludo King"

private val cFlagsBase = listOf(
    "-Wall",
    "-Qunused-arguments",
    "-fvisibility=hidden",
    "-fvisibility-inlines-hidden",
    "-fno-exceptions",
    "-fno-stack-protector",
    "-fomit-frame-pointer",
    "-Wno-builtin-macro-redefined",
    "-Wno-unused-value",
    "-D__FILE__=__FILE_NAME__",
)
private val cppFlagsBase = cFlagsBase + "-fno-rtti"
private val releaseFlags = listOf(
    "-flto",
    "-ffunction-sections",
    "-fdata-sections",
    "-Wl,--gc-sections",
    "-fno-unwind-tables",
    "-fno-asynchronous-unwind-tables",
    "-Wl,--exclude-libs,ALL",
)

apksign {
    storeFileProperty = "KEYSTORE_FILE"
    storePasswordProperty = "KEYSTORE_PASSWORD"
    keyAliasProperty = "KEY_ALIAS"
    keyPasswordProperty = "KEY_PASSWORD"
}

protobuf {
    protoc { artifact = libs.protobuf.protoc.get().toString() }
    generateProtoTasks {
        ofNonTest().forEach { task ->
            task.builtins {
                id("java") { option("lite") }
                id("kotlin") { option("lite") }
            }
        }
    }
}

android {
    namespace = "me.weishu.kernelsu"
    buildToolsVersion = buildToolsVer
    ndkVersion = ndkVer

    compileSdk {
        version = release(compileSdkInt) {
            minorApiLevel = compileSdkMinor
        }
    }

    defaultConfig {
        applicationId = managerPackageName
        minSdk = minSdkInt
        targetSdk = targetSdkInt
        versionCode = appVersionCode
        versionName = appVersionName

        buildConfigField("boolean", "IS_PR_BUILD", isPrBuild.toString())
        resValue("string", "app_name", managerName)

        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64", "riscv64")
        }

        externalNativeBuild {
            cmake {
                arguments += "-DANDROID_STL=none"
                cFlags += cFlagsBase + "-std=c2x"
                cppFlags += cppFlagsBase + "-std=c++2b"
            }
        }
    }

    buildTypes {
        debug {
            externalNativeBuild {
                cmake {
                    arguments += listOf(
                        "-DCMAKE_CXX_FLAGS_DEBUG=-Og",
                        "-DCMAKE_C_FLAGS_DEBUG=-Og",
                    )
                }
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            vcsInfo.include = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            externalNativeBuild {
                cmake {
                    val symbolsDir = "${layout.buildDirectory.get().asFile.absolutePath}/symbols"
                    val linkerFlags = "-Wl,--gc-sections -Wl,--exclude-libs,ALL -Wl,--icf=all -s -Wl,--hash-style=sysv -Wl,-z,norelro"
                    cFlags += releaseFlags
                    cppFlags += releaseFlags
                    arguments += listOf(
                        "-DDEBUG_SYMBOLS_PATH=$symbolsDir",
                        "-DCMAKE_BUILD_TYPE=Release",
                        "-DCMAKE_CXX_FLAGS_RELEASE=-Oz -DNDEBUG",
                        "-DCMAKE_C_FLAGS_RELEASE=-Oz -DNDEBUG",
                        "-DCMAKE_SHARED_LINKER_FLAGS=$linkerFlags",
                    )
                }
            }
        }
    }

    buildFeatures {
        aidl = true
        buildConfig = true
        resValues = true
        compose = true
        prefab = true
    }

    packaging {
        dex { useLegacyPackaging = true }
        jniLibs {
            useLegacyPackaging = true
            excludes += "lib/*/libandroidx.graphics.path.so"
        }
    }

    externalNativeBuild {
        cmake { path = file("src/main/cpp/CMakeLists.txt") }
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    androidResources { generateLocaleConfig = true }

    lint {
        abortOnError = true
        checkReleaseBuilds = false
    }

    compileOptions {
        sourceCompatibility = javaSource
        targetCompatibility = javaTarget
    }
}

androidComponents {
    onVariants(selector().withBuildType("release")) {
        it.packaging.resources.excludes.addAll(listOf("META-INF/**", "kotlin/**", "**.bin"))
    }
}

base {
    archivesName.set("${managerName.replace(" ", "_")}_${appVersionName}_${appVersionCode}")
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.webkit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.com.github.topjohnwu.libsu.core)
    implementation(libs.com.github.topjohnwu.libsu.io)
    implementation(libs.com.github.topjohnwu.libsu.service)
    implementation(libs.dev.rikka.rikkax.parcelablelist)
    implementation(libs.hiddenapibypass)
    implementation(libs.lsposed.cxx)

    implementation(libs.appiconloader)
    implementation(libs.material.kolor)
    implementation(libs.miuix.blur)
    implementation(libs.miuix.icons)
    implementation(libs.miuix.nav)
    implementation(libs.miuix.preference)
    implementation(libs.miuix.ui)

    implementation(libs.commonmark)
    implementation(libs.commonmark.ext.autolink)
    implementation(libs.commonmark.ext.gfm.strikethrough)
    implementation(libs.commonmark.ext.gfm.tables)
    implementation(libs.commonmark.ext.task.list.items)

    implementation(platform(libs.okhttp.bom))
    implementation(libs.okhttp)
    implementation(libs.commons.compress)
    implementation(libs.xz)
    implementation(libs.protobuf.kotlin.lite)

    testImplementation(libs.junit)
}

kotlin {
    compilerOptions {
        freeCompilerArgs.addAll(
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
        )
    }
}
