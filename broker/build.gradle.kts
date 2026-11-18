plugins {
    application
}

dependencies {
    implementation(project(":common"))
}

application {
    mainClass = "broker.Broker"
}
