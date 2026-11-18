// System tests run the messaging system the way it is used by hand: the RMI
// registry, the broker and every client each run in their own JVM, started
// through the scripts in scripts/. The output of every process is saved to a
// .txt file under build/system-test-logs/ so a run can be inspected afterwards.

dependencies {
    // Only the remote interfaces: one test asks the broker whether a client has
    // finished binding to its queues before it starts sending.
    testImplementation(project(":common"))
}

val installedBroker = rootDir.resolve("broker/build/install/broker")
val installedClient = rootDir.resolve("client/build/install/client")
val commonJar = rootDir.resolve("common/build/libs/common.jar")

tasks.test {
    // The scripts launch the installed distributions, so build them first.
    dependsOn(":broker:installDist", ":client:installDist", ":common:jar")

    // The processes under test are not on this module's classpath, so declare
    // them as inputs. Otherwise Gradle would skip the tests as up to date after
    // a change to the broker or the client.
    inputs.dir(installedBroker).withPropertyName("installedBroker")
    inputs.dir(installedClient).withPropertyName("installedClient")
    inputs.file(commonJar).withPropertyName("commonJar")

    systemProperty("systemTest.projectRoot", rootDir.absolutePath)
    systemProperty(
        "systemTest.logDirectory",
        layout.buildDirectory.dir("system-test-logs").get().asFile.absolutePath)
}
