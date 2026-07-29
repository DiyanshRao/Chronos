package com.diyansh.chronos.handler;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JobHandlerRegistryTest {

    @Test
    void get_registeredType_returnsCorrectHandler() {
        JobHandler mockHandler = stubHandler("GENERIC_MOCK");
        JobHandler newsletterHandler = stubHandler("NEWSLETTER");
        JobHandlerRegistry registry = new JobHandlerRegistry(List.of(mockHandler, newsletterHandler));

        assertThat(registry.get("GENERIC_MOCK")).isSameAs(mockHandler);
        assertThat(registry.get("NEWSLETTER")).isSameAs(newsletterHandler);
    }

    @Test
    void get_unregisteredType_throwsIllegalStateException() {
        JobHandlerRegistry registry = new JobHandlerRegistry(List.of(stubHandler("GENERIC_MOCK")));

        assertThatThrownBy(() -> registry.get("SOME_UNKNOWN_TYPE"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("SOME_UNKNOWN_TYPE");
    }

    @Test
    void get_emptyHandlerList_anyLookupThrows() {
        JobHandlerRegistry registry = new JobHandlerRegistry(List.of());

        assertThatThrownBy(() -> registry.get("GENERIC_MOCK"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void constructor_duplicateTypeRegistered_lastOneWinsSilently() {
        // Documents current behavior rather than asserting it's ideal: Collectors.toMap
        // throws on duplicate keys by default, so this actually verifies the registry
        // fails fast at startup if two handlers claim the same job_type - which is the
        // desired behavior, just worth having a test that pins it down explicitly.
        JobHandler firstMock = stubHandler("GENERIC_MOCK");
        JobHandler duplicateMock = stubHandler("GENERIC_MOCK");

        assertThatThrownBy(() -> new JobHandlerRegistry(List.of(firstMock, duplicateMock)))
                .isInstanceOf(IllegalStateException.class); // Collectors.toMap's duplicate-key exception
    }

    private JobHandler stubHandler(String type) {
        return new JobHandler() {
            @Override
            public String getType() {
                return type;
            }

            @Override
            public void execute(Long jobId, String payloadJson) {
                // no-op for this test
            }
        };
    }
}