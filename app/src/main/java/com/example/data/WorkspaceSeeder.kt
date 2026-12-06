package com.example.data

import android.content.Context
import java.io.File

object WorkspaceSeeder {

    fun ensureWorkspace(context: Context): File {
        val workspace = File(context.filesDir, "ApexWorkspace")
        if (!workspace.exists()) workspace.mkdirs()

        val scriptsDir = File(workspace, "PythonScripts").apply { mkdirs() }
        val projectsDir = File(workspace, "Projects").apply { mkdirs() }
        val buildsDir = File(workspace, "Builds").apply { mkdirs() }
        val binaryDir = File(workspace, "Binaries").apply { mkdirs() }

        val helloPy = File(scriptsDir, "hello_apex.py")
        if (!helloPy.exists()) {
            helloPy.writeText(
                """
                # ApexFiles Built-in Python 3 Engine Demo
                # Author: ApexMods
                import math
                import os
                import hashlib

                def banner(title):
                    line = "=" * (len(title) + 8)
                    print(line)
                    print("   " + title)
                    print(line)

                banner("ApexFiles Python Runtime by ApexMods")
                print("Working directory:", os.getcwd())

                primes = []
                for n in range(2, 50):
                    is_prime = True
                    for d in range(2, int(math.sqrt(n)) + 1):
                        if n % d == 0:
                            is_prime = False
                            break
                    if is_prime:
                        primes.append(n)

                print("Primes up to 50:", primes)
                digest = hashlib.sha256("ApexMods".encode()).hexdigest()
                print("SHA-256('ApexMods'):", digest)
                """.trimIndent() + "\n"
            )
        }

        val hexDemo = File(binaryDir, "apex_sample.bin")
        if (!hexDemo.exists()) {
            val header = byteArrayOf(
                0x7F, 0x45, 0x4C, 0x46, // ELF magic
                0x02, 0x01, 0x01, 0x00,
                0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00
            )
            val payload = "APEXMODS_NDK_BINARY_PAYLOAD_V1\u0000\u0001\u0002\u00FF\u00FE\u00CA\u00FE\u00BA\u00BE".toByteArray()
            hexDemo.writeBytes(header + payload)
        }

        // Seed starter Android NDK + APK project
        val ndkProj = File(projectsDir, "HelloApexNDK").apply { mkdirs() }
        val jniDir = File(ndkProj, "jni").apply { mkdirs() }
        val srcDir = File(ndkProj, "src/com/apexmods/hellondk").apply { mkdirs() }
        val resValuesDir = File(ndkProj, "res/values").apply { mkdirs() }
        val assetsDir = File(ndkProj, "assets").apply { mkdirs() }

        val manifestFile = File(ndkProj, "AndroidManifest.xml")
        if (!manifestFile.exists()) {
            manifestFile.writeText(
                """
                <?xml version="1.0" encoding="utf-8"?>
                <manifest xmlns:android="http://schemas.android.com/apk/res/android"
                    package="com.apexmods.hellondk"
                    android:versionCode="1"
                    android:versionName="1.0.0">

                    <uses-sdk android:minSdkVersion="24" android:targetSdkVersion="35" />

                    <application
                        android:label="HelloApexNDK"
                        android:debuggable="true">
                        <activity
                            android:name=".MainActivity"
                            android:exported="true">
                            <intent-filter>
                                <action android:name="android.intent.action.MAIN" />
                                <category android:name="android.intent.category.LAUNCHER" />
                            </intent-filter>
                        </activity>
                    </application>
                </manifest>
                """.trimIndent() + "\n"
            )
        }

        val nativeC = File(jniDir, "native-lib.c")
        if (!nativeC.exists()) {
            nativeC.writeText(
                """
                #include <jni.h>
                #include <string.h>

                JNIEXPORT jstring JNICALL
                Java_com_apexmods_hellondk_MainActivity_stringFromJNI(JNIEnv* env, jobject thiz) {
                    const char* msg = "Hello from ApexMods Native NDK C++ Engine!";
                    return (*env)->NewStringUTF(env, msg);
                }
                """.trimIndent() + "\n"
            )
        }

        val androidMk = File(jniDir, "Android.mk")
        if (!androidMk.exists()) {
            androidMk.writeText(
                """
                LOCAL_PATH := $(call my-dir)

                include $(CLEAR_VARS)
                LOCAL_MODULE    := apexnative
                LOCAL_SRC_FILES := native-lib.c
                LOCAL_LDLIBS    := -llog
                include $(BUILD_SHARED_LIBRARY)
                """.trimIndent() + "\n"
            )
        }

        val cmakeLists = File(jniDir, "CMakeLists.txt")
        if (!cmakeLists.exists()) {
            cmakeLists.writeText(
                """
                cmake_minimum_required(VERSION 3.22.1)
                project("apexnative")

                add_library(apexnative SHARED native-lib.c)
                find_library(log-lib log)
                target_link_libraries(apexnative ${'$'}{log-lib})
                """.trimIndent() + "\n"
            )
        }

        val javaMain = File(srcDir, "MainActivity.java")
        if (!javaMain.exists()) {
            javaMain.writeText(
                """
                package com.apexmods.hellondk;

                import android.app.Activity;
                import android.os.Bundle;
                import android.widget.TextView;

                public class MainActivity extends Activity {
                    static {
                        System.loadLibrary("apexnative");
                    }

                    public native String stringFromJNI();

                    @Override
                    protected void onCreate(Bundle savedInstanceState) {
                        super.onCreate(savedInstanceState);
                        TextView tv = new TextView(this);
                        tv.setText(stringFromJNI());
                        setContentView(tv);
                    }
                }
                """.trimIndent() + "\n"
            )
        }

        val stringsXml = File(resValuesDir, "strings.xml")
        if (!stringsXml.exists()) {
            stringsXml.writeText(
                """
                <resources>
                    <string name="app_name">HelloApexNDK</string>
                    <string name="author">ApexMods</string>
                </resources>
                """.trimIndent() + "\n"
            )
        }

        val readmeAsset = File(assetsDir, "build_info.txt")
        if (!readmeAsset.exists()) {
            readmeAsset.writeText("Built with ApexFiles NDK & APK Studio by ApexMods\n")
        }

        // Ensure builds directory exists
        buildsDir.mkdirs()

        return workspace
    }
}
