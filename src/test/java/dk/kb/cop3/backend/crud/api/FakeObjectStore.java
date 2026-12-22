package dk.kb.cop3.backend.crud.api;

import dk.kb.cop3.backend.crud.database.hibernate.AuditTrail;

import java.util.ArrayList;
import java.util.List;

/** Records the calls made to it. Reads, delete and commit can fail, as they can against a database. */
class FakeObjectStore implements ObjectStore {

    final List<String> calls = new ArrayList<>();
    java.lang.Object[] lastState;
    long comments;
    long tags;
    AuditTrail audit;
    RuntimeException readFailure;
    RuntimeException deleteFailure;
    RuntimeException commitFailure;

    @Override
    public java.lang.Object[] lastState(String id) {
        record("lastState", readFailure);
        return lastState;
    }

    @Override
    public long countComments(String id) {
        calls.add("countComments");
        return comments;
    }

    @Override
    public long countTags(String id) {
        calls.add("countTags");
        return tags;
    }

    @Override
    public void saveAudit(AuditTrail row) {
        calls.add("saveAudit");
        audit = row;
    }

    @Override
    public void deleteAndFlush(String id) {
        record("deleteAndFlush", deleteFailure);
    }

    @Override
    public void commit() {
        record("commit", commitFailure);
    }

    @Override
    public void rollback() {
        calls.add("rollback");
    }

    private void record(String call, RuntimeException failure) {
        calls.add(call);
        if (failure != null) {
            throw failure;
        }
    }
}
