package com.meridian.sentinel.store.transaction;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.sql.SQLTransientConnectionException;
import java.util.concurrent.atomic.AtomicInteger;

import com.meridian.sentinel.store.feed.FeedRecordWriter;
import com.meridian.sentinel.store.transaction.HospitalCaseRepository.FailureClass;
import com.meridian.sentinel.store.transaction.RecordTransactionService.Rejection;
import com.meridian.sentinel.store.workflow.MessageProgressStore;
import com.meridian.sentinel.store.workflow.WorkflowEngine;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class DatabaseFailuresTest {
    @Test
    void identifiesConnectionFailureStatesAndNestedSqlExceptions() {
        assertTrue(DatabaseFailures.isConnectionFailure(new SQLTransientConnectionException("lost", "08006")));
        assertTrue(DatabaseFailures.isConnectionFailure(new SQLException("shutdown", "57P01")));
        assertTrue(DatabaseFailures.isConnectionFailure(new SQLException("oracle network", null, 17002)));
        SQLException batch = new SQLException("batch", "HY000");
        batch.setNextException(new SQLException("connection lost", "08006"));
        assertTrue(DatabaseFailures.isConnectionFailure(batch));
        assertTrue(DatabaseFailures.isConnectionFailure(new DataAccessResourceFailureException("unavailable")));
    }

    @Test
    void doesNotMisclassifyConstraintOrUnsupportedSavepointFailures() {
        assertFalse(DatabaseFailures.isConnectionFailure(new SQLException("unique", "23505")));
        assertFalse(DatabaseFailures.isConnectionFailure(new SQLFeatureNotSupportedException("savepoint")));
    }

    @Test
    void rejectsInconsistentFailureContracts() {
        assertThrows(IllegalArgumentException.class,
                () -> new Rejection(FailureClass.VALIDATION, "SCHEMA_MISSING:common.status", "REFERENTIAL_WAIT"));
        assertThrows(IllegalArgumentException.class,
                () -> new Rejection(FailureClass.TRANSIENT, "RETRY_PENDING", "REJECT_TRANSIENT"));
    }

    @Test
    void processDeliverySkipsValidationForACompletedDelivery() {
        MessageProgressStore progress = mock(MessageProgressStore.class);
        WorkflowEngine workflow = mock(WorkflowEngine.class);
        FeedRecordWriter writer = mock(FeedRecordWriter.class);
        OutcomeRepository outcomes = mock(OutcomeRepository.class);
        HospitalCaseRepository cases = mock(HospitalCaseRepository.class);
        RecordTransactionService service = new RecordTransactionService(progress, workflow, writer, outcomes, cases);
        org.mockito.Mockito.when(progress.beginRecord(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.eq(1), org.mockito.ArgumentMatchers.eq(0)))
                .thenReturn(MessageProgressStore.RecordStatus.MESSAGE_COMPLETE);
        AtomicInteger callbacks = new AtomicInteger();

        TransactionSynchronizationManager.setActualTransactionActive(true);
        try {
            RecordTransactionService.ProcessingResult result = service.processDelivery(
                    com.meridian.sentinel.store.workflow.MessageIdentity.deliveryId("duplicate"), 1, 0,
                    () -> {
                        callbacks.incrementAndGet();
                        throw new AssertionError("Validation callback must be skipped for a duplicate delivery.");
                    });
            assertTrue(callbacks.get() == 0);
            assertTrue(result.status() == RecordTransactionService.ProcessingStatus.DUPLICATE_DELIVERY);
        } finally {
            TransactionSynchronizationManager.setActualTransactionActive(false);
        }
    }

    @Test
    void coordinatorRequiresTransactionWhenInvokedWithoutSpringProxy() {
        MessageProgressStore progress = mock(MessageProgressStore.class);
        WorkflowEngine workflow = mock(WorkflowEngine.class);
        FeedRecordWriter writer = mock(FeedRecordWriter.class);
        OutcomeRepository outcomes = mock(OutcomeRepository.class);
        HospitalCaseRepository cases = mock(HospitalCaseRepository.class);
        RecordTransactionService service = new RecordTransactionService(progress, workflow, writer, outcomes, cases);

        assertThrows(IllegalStateException.class, () -> service.processRecord(null, 1, null, null));
        assertThrows(IllegalStateException.class, () -> service.processEnvelopeFailure(null));
        verifyNoInteractions(progress, workflow, writer, outcomes, cases);
    }
}