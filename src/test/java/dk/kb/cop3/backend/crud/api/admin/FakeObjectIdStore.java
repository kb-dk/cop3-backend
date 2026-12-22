package dk.kb.cop3.backend.crud.api.admin;

import dk.kb.cop3.backend.crud.database.ObjectIdStore;
import java.util.ArrayList;
import java.util.List;

/**
 * One edition with at most one category, recording the calls made to it.
 * A read for any other edition or category fails the test. Reads, commit and rollback can fail.
 */
class FakeObjectIdStore implements ObjectIdStore {

    static final String EDITION = "/images/test/2000/jan/editions";

    final List<String> calls = new ArrayList<>();
    boolean exists = true;
    List<String> ids = List.of();
    String categoryId;
    List<String> categoryIds = List.of();
    RuntimeException readFailure;
    RuntimeException commitFailure;
    RuntimeException rollbackFailure;

    @Override
    public boolean editionExists(String editionId) {
        only(EDITION, editionId);
        record("editionExists", readFailure);
        return exists;
    }

    @Override
    public List<String> objectIds(String editionId) {
        only(EDITION, editionId);
        record("objectIds", null);
        return exists ? ids : List.of();
    }

    @Override
    public List<String> objectIdsInCategory(String editionId, String category) {
        only(EDITION, editionId);
        only(categoryId, category);
        record("objectIdsInCategory", null);
        return exists ? categoryIds : List.of();
    }

    @Override
    public void commit() {
        record("commit", commitFailure);
    }

    @Override
    public void rollback() {
        record("rollback", rollbackFailure);
    }

    // An Error, so the code under test cannot turn it into a 500.
    private static void only(String expected, String actual) {
        if (!actual.equals(expected)) {
            throw new AssertionError("read of " + actual + ", expected " + expected);
        }
    }

    private void record(String call, RuntimeException failure) {
        calls.add(call);
        if (failure != null) {
            throw failure;
        }
    }
}
