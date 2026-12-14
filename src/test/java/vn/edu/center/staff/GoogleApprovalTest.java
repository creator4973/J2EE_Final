package vn.edu.center.staff;

import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class GoogleApprovalTest {
    private final GoogleAccess store=mock(GoogleAccess.class);
    private final GoogleLogin login=new GoogleLogin("example","stub",store);

    static OidcIdToken token(String sub, String email, boolean verified) {
        return OidcIdToken.withTokenValue("test-id").subject(sub).issuer("https://accounts.google.com")
            .issuedAt(Instant.now().minusSeconds(20)).expiresAt(Instant.now().plusSeconds(200))
            .claim("email",email).claim("email_verified",verified).build();
    }

    @Test void absentOrPartialConfigDoesNotStartGoogle() {
        assertThat(new GoogleLogin("","",store).enabled()).isFalse();
        assertThat(new GoogleLogin("only-id"," ",store).enabled()).isFalse();
        assertThat(new GoogleLogin("","only-secret",store).enabled()).isFalse();
    }

    @Test void unverifiedOrUntrustedAddressCannotEvenRequestAccess() {
        assertThatThrownBy(()->login.identify(token("x","tutor@gmail.com",false)))
                .isInstanceOf(OAuth2AuthenticationException.class);
        assertThatThrownBy(()->login.identify(token("x","tutor@gmail.com.example",true)))
                .isInstanceOf(OAuth2AuthenticationException.class);
        verifyNoInteractions(store);
    }

    @Test void verifiedWorkspaceAccountMustMatchTheHostedDomain() {
        var accepted=OidcIdToken.withTokenValue("t").subject("employee-id")
            .claim("email","mai@center.example").claim("email_verified",true).claim("hd","center.example").build();
        when(store.request("employee-id","mai@center.example")).thenReturn(Optional.of(new GoogleAccess.Binding(8,"mai","ASSISTANT")));
        assertThat(login.identify(accepted).getName()).isEqualTo("mai");
        var mismatch=OidcIdToken.withTokenValue("t").subject("employee-id")
            .claim("email","mai@center.example").claim("email_verified",true).claim("hd","other.example").build();
        assertThatThrownBy(()->login.identify(mismatch)).isInstanceOf(OAuth2AuthenticationException.class);
        verify(store,times(1)).request("employee-id","mai@center.example");
    }

    @Test void aFailedDatabaseCheckNeverGrantsAccess() {
        when(store.request("g","staff@gmail.com")).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("Unreachable"));
        assertThatThrownBy(()->login.identify(token("g","staff@gmail.com",true)))
            .isInstanceOfSatisfying(OAuth2AuthenticationException.class,
                ex->assertThat(ex.getError().getErrorCode()).isEqualTo("lookup_failed"));
    }

    @Test void newSubjectCannotEnterBySharingAnApprovedEmail() {
        when(store.request("new-id","tutor@gmail.com")).thenReturn(Optional.empty());
        assertThatThrownBy(()->login.identify(token("new-id","tutor@gmail.com",true)))
                .isInstanceOfSatisfying(OAuth2AuthenticationException.class,
                    ex->assertThat(ex.getError().getErrorCode()).isEqualTo("pending"));
        verify(store).request("new-id","tutor@gmail.com");
    }

    @Test void approvedUserKeepsStaffIdentityAndLosesAccessWhenLinkIsRevoked() {
        var b=new GoogleAccess.Binding(42,"co-mai","TEACHER");
        when(store.request("google-id","tutor@gmail.com")).thenReturn(Optional.of(b));
        var who=login.identify(token("google-id","tutor@gmail.com",true));
        assertThat(who.getName()).isEqualTo("co-mai");
        assertThat(who.getAuthorities()).extracting(a->a.getAuthority()).containsExactly("ROLE_TEACHER");
        when(store.binding("google-id","tutor@gmail.com")).thenReturn(Optional.of(b),Optional.empty());
        assertThat(login.stillApproved(who)).isTrue();
        assertThat(login.stillApproved(who)).isFalse();
    }

    @Test void aNewBindingOrChangedRoleInvalidatesTheOldSession() {
        when(store.request("google-id","tutor@gmail.com")).thenReturn(Optional.of(new GoogleAccess.Binding(42,"co-mai","ASSISTANT")));
        var who=login.identify(token("google-id","tutor@gmail.com",true));
        when(store.binding("google-id","tutor@gmail.com")).thenReturn(
            Optional.of(new GoogleAccess.Binding(43,"co-mai","ASSISTANT")),Optional.of(new GoogleAccess.Binding(42,"co-mai","ADMIN")));
        assertThat(login.stillApproved(who)).isFalse();
        assertThat(login.stillApproved(who)).isFalse();
    }
}
