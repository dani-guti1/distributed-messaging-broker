plugins {
    application
}

dependencies {
    implementation(project(":common"))

    // End-to-end tests start a real broker in the test JVM.
    testImplementation(project(":broker"))
}

application {
    // Interactive test console. The other example programs (Sender, Receiver)
    // are launched through scripts/run-client.sh.
    mainClass = "messaging.apps.InteractiveConsole"
}
