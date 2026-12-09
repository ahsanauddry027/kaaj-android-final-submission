package app.kaaj.identity.internal;

import app.kaaj.identity.CurrentUser;
import app.kaaj.shared.CursorPage;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/accounts")
class AdminAccountController {
    record Deletion(String reason) {}

    private final AdminAccounts accounts;
    private final CurrentUser user;

    AdminAccountController(AdminAccounts accounts, CurrentUser user) {
        this.accounts = accounts;
        this.user = user;
    }

    @GetMapping
    CursorPage<AdminAccounts.Account> list(@RequestParam(defaultValue = "") String q,
                                          @RequestParam(required = false) UUID cursor,
                                          @RequestParam(defaultValue = "20") int size) {
        return accounts.list(q, cursor, size);
    }

    @PostMapping("/{id}/delete")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable UUID id, @RequestBody Deletion request) {
        accounts.delete(id, user.id(), request.reason());
    }
}
