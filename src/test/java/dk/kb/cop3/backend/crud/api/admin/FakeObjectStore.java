package dk.kb.cop3.backend.crud.api.admin;

import dk.kb.cop3.backend.crud.database.ObjectStore;
import dk.kb.cop3.backend.crud.database.hibernate.AuditTrail;

import java.util.ArrayList;
import java.util.List;

/** Records the calls made to it, with their ids. Reads, delete, commit and rollback can fail. */
class FakeObjectStore implements ObjectStore {

    final List<String> calls = new ArrayList<>();
    java.lang.Object[] lastState;
    long comments;
    long tags;
    AuditTrail audit;
    RuntimeException readFailure;
    RuntimeException deleteFailure;
    RuntimeException commitFailure;
    RuntimeException rollbackFailure;

    @Override
    public java.lang.Object[] lastState(String id) {
        record("lastState:" + id, readFailure);
        return lastState;
    }

    @Override
    public long countComments(String id) {
        calls.add("countComments:" + id);
        return comments;
    }

    @Override
    public long countTags(String id) {
        calls.add("countTags:" + id);
        return tags;
    }

    @Override
    public void saveAudit(AuditTrail row) {
        calls.add("saveAudit");
        audit = row;
    }

    @Override
    public void deleteAndFlush(String id) {
        record("deleteAndFlush:" + id, deleteFailure);
    }

    @Override
    public void commit() {
        record("commit", commitFailure);
    }

    @Override
    public void rollback() {
        record("rollback", rollbackFailure);
    }

    private void record(String call, RuntimeException failure) {
        calls.add(call);
        if (failure != null) {
            throw failure;
        }
    }
}
