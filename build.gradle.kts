plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.room) apply false
}

// Shown by ./gradlew without arguments.
defaultTasks("usage")

val usage = """
    SPECTRALIS

    ./gradlew <task> [options]

    Devices
      --serial <serial>                    use only this device, in any task below that needs one;
                                           "adb devices" lists them. Without it, every connected device is used

    Install
      :app:installDebug                    build and install on every connected device
      :app:uninstallDebug                  remove the app and its progress from every connected device

    Check
      test                                 unit tests of all modules
      lintDebug                            Android lint
      connectedDebugAndroidTest            device tests; they reset the app's saved data and then uninstall it

    Build
      assembleDebug                        app/build/outputs/apk/debug
      assembleRelease                      app/build/outputs/apk/release, unsigned
          -PappVersion=<1.2.3>             the version to build; "dev" without it

    Any task
      --continue                           go on after a failure, to see all of them
      --rerun-tasks                        run even what is up to date
      -q, --info, --stacktrace             less or more output

    More
      tasks --all                          every task
      help --task <task>                   the options of one task
      --help                               every Gradle option
""".trimIndent()

tasks.register("usage") {
    group = "help"
    description = "Shows the tasks and options of this project."
    val text = usage
    doLast { println(text) }
}
