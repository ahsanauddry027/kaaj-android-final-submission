package app.kaaj.identity.internal;

import app.kaaj.identity.AuditLog;
import app.kaaj.identity.Role;
import app.kaaj.shared.CursorPage;
import app.kaaj.shared.FileStore;
import app.kaaj.shared.KaajException;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class AdminAccounts {
    record Account(UUID id, String email, Role role, String name) {}

    private final AccountStore store;
    private final AuditLog audit;
    private final FileStore files;

    AdminAccounts(AccountStore store, AuditLog audit, FileStore files) {
        this.store = store;
        this.audit = audit;
        this.files = files;
    }

    CursorPage<Account> list(String search, UUID after, int size) {
        return store.list(search, after, size);
    }

    @Transactional
    public void delete(UUID target, UUID admin, String reason) {
        String note = reason == null ? "" : reason.strip();
        if (note.codePoints().allMatch(c -> Character.isWhitespace(c) || Character.isSpaceChar(c))
                || note.length() > 500 || note.indexOf('\0') >= 0) {
            throw KaajException.badRequest("account.delete.reason");
        }
        var user = store.lockAccount(target).orElseThrow(() -> KaajException.notFound("auth.user-not-found"));
        if (user.role() == Role.ADMIN || target.equals(admin)) throw KaajException.forbidden("account.delete.admin");
        for (String key : store.delete(user)) files.replaceOnCommit(null, key);
        audit.record(admin, "ACCOUNT_DELETED", "user:" + target, Map.of("role", user.role().name(), "reason", note));
    }
}
