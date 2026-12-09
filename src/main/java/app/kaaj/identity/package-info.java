/**
 * Identity module: users, roles, sessions and the audit log.
 * <p>
 * Member-3 owns the parts built here in the shared setup: the roles, the first admin account (S6) and the
 * audit log. The backend verifies new email addresses before account creation.
 * Sign-in uses the existing session and {@link app.kaaj.identity.CurrentUser} API.
 */
package app.kaaj.identity;
