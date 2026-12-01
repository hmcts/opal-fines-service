package uk.gov.hmcts.opal.service.refdata;

import static uk.gov.hmcts.opal.service.refdata.EmulatorUtil.SUBSCRIPTION;
import static uk.gov.hmcts.opal.service.refdata.EmulatorUtil.TOPIC;

import java.time.Duration;
import java.util.UUID;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.Network;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

public final class RefDataServiceBusEmulator {

    private static final int AMQP_PORT = 5672;
    private static final String SQL_HOST = "mssql";
    private static final Duration STARTUP_TIMEOUT = Duration.ofMinutes(2);
    private static final Duration SCHEDULER_DELAY = Duration.ofHours(1);

    private RefDataServiceBusEmulator() {
    }

    public static void configure(DynamicPropertyRegistry registry) {
        registry.add("opal.common.service-bus.connection-string", RefDataServiceBusEmulator::connectionString);
        registry.add("opal.ref-data.service-bus.consumer-enabled", () -> true);
        registry.add("opal.report.service-bus.consumer-enabled", () -> false);
        registry.add("opal.ref-data.service-bus.topic-name", () -> TOPIC);
        registry.add("opal.ref-data.service-bus.subscription-name", () -> SUBSCRIPTION);
        // These tests invoke the session puller directly.
        registry.add("opal.ref-data.service-bus.initial-delay-seconds", SCHEDULER_DELAY::toSeconds);
        registry.add("opal.ref-data.service-bus.fixed-delay-seconds", SCHEDULER_DELAY::toSeconds);
        registry.add("opal.ref-data.service-bus.receive-timeout-seconds", () -> 3);
        registry.add("opal.ref-data.service-bus.max-messages-per-session", () -> 50);
    }

    public static String connectionString() {
        return Broker.CONNECTION_STRING;
    }

    private static String startBroker() {
        Network network = Network.newNetwork();
        String sqlPassword = "Opal!" + UUID.randomUUID();
        GenericContainer<?> sql = new GenericContainer<>(
            DockerImageName.parse("mcr.microsoft.com/mssql/server:2022-latest"))
            .withNetwork(network)
            .withNetworkAliases(SQL_HOST)
            .withEnv("ACCEPT_EULA", "Y")
            .withEnv("MSSQL_SA_PASSWORD", sqlPassword)
            .waitingFor(Wait.forLogMessage(".*SQL Server is now ready for client connections.*\\n", 1))
            .withStartupTimeout(STARTUP_TIMEOUT);

        GenericContainer<?> emulator = new GenericContainer<>(
            DockerImageName.parse("mcr.microsoft.com/azure-messaging/servicebus-emulator:latest"))
            .withNetwork(network)
            .dependsOn(sql)
            .withEnv("ACCEPT_EULA", "Y")
            .withEnv("SQL_SERVER", SQL_HOST)
            .withEnv("MSSQL_SA_PASSWORD", sqlPassword)
            .withCopyFileToContainer(MountableFile.forClasspathResource("refdata-service-bus.json"),
                "/ServiceBus_Emulator/ConfigFiles/Config.json")
            .withExposedPorts(AMQP_PORT)
            .waitingFor(Wait.forLogMessage(".*Emulator Service is Successfully Up!.*\\n", 1))
            .withStartupTimeout(STARTUP_TIMEOUT);
        emulator.start();

        return ("Endpoint=sb://%s:%d;SharedAccessKeyName=RootManageSharedAccessKey;"
            + "SharedAccessKey=SAS_KEY_VALUE;UseDevelopmentEmulator=true;")
            .formatted(emulator.getHost(), emulator.getMappedPort(AMQP_PORT));
    }

    private static final class Broker {
        private static final String CONNECTION_STRING = startBroker();
    }
}
