package uk.gov.hmcts.opal.util;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verifyNoInteractions;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import uk.gov.hmcts.opal.common.user.authentication.service.SystemUserAuthenticationService;
import uk.gov.hmcts.opal.common.util.SecurityUtil;
import uk.gov.hmcts.opal.config.task.TaskConfiguration;
import uk.gov.hmcts.opal.common.user.authentication.service.SystemUserEnum;

public class TaskRunnerUtilTest {
    @Test
    void isAutomatedTaskReturnsFalseWhenNoAutomatedTaskArguments() {
        assertThat(TaskRunnerUtil.isAutomatedTask(new String[] { "someRandomArgument" })).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = { "AllPayOutFileGenerationJob", "AntCsvFileGenerationJob" })
    void getAutomatedTaskNameReturnsTaskName(String taskName) {
        assertThat(TaskRunnerUtil.getAutomatedTaskName(new String[] { "AutomatedTask:" + taskName }))
            .isEqualTo(taskName);
    }

    @Test
    void isAutomatedTaskShouldThrowExceptionWhenMultipleTasksFound() {
        var exception = assertThrows(
            IllegalArgumentException.class,
            () -> TaskRunnerUtil.isAutomatedTask(new String[] {
                "AutomatedTask:AllPayOutFileGenerationJob",
                "someRandomArgument",
                "AutomatedTask:CAPSReport"
            })
        );

        assertThat(exception.getMessage()).isEqualTo("Multiple automated tasks found");
    }

    @Test
    void isAutomatedTaskReturnsTrueWhenSingleArgumentHasAutomatedTaskPrefix() {
        String[] args = { "AutomatedTask:AllPayOutFileGenerationJob" };

        assertThat(TaskRunnerUtil.isAutomatedTask(args)).isTrue();
    }

    @Test
    void isAutomatedTaskReturnsFalseWhenSingleArgumentHasIncorrectPrefix() {
        String[] args = { "InvalidTask:AllPayOutFileGenerationJob" };

        assertThat(TaskRunnerUtil.isAutomatedTask(args)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = { "automatedAllPayOutFileGenerationJob", "automatedAntCsvFileGenerationJob" })
    void runAutomatedTaskRunsNamedTaskAsSystemUserAndClearsSecurityContext(String taskName) {
        var task = mock(TaskConfiguration.class);
        var otherTask = mock(TaskConfiguration.class);
        var authenticationService = mock(SystemUserAuthenticationService.class);
        var taskRunner = new TaskRunnerUtil(
            Map.of(taskName, task, "otherTask", otherTask), authenticationService
        );

        try (var securityUtil = mockStatic(SecurityUtil.class)) {
            taskRunner.runAutomatedTask(taskName);

            var executionOrder = inOrder(authenticationService, task);
            executionOrder.verify(authenticationService).setupAsSystemUser(SystemUserEnum.OPAL_SYSTEM_USER);
            executionOrder.verify(task).run();
            verifyNoInteractions(otherTask);
            securityUtil.verify(SecurityUtil::clearSecurityContext);
        }
    }
}

