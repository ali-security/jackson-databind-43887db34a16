package tools.jackson.databind.views;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.fasterxml.jackson.annotation.JsonView;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.annotation.JsonPOJOBuilder;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

/**
 * [databind#5969] / [databind#5971] (builder unwrapped path): @JsonView bypass
 * for regular (non-creator) and creator properties handled by
 * {@code BuilderBasedDeserializer.deserializeUsingPropertyBasedWithUnwrapped()}.
 *
 * A builder with a property-based creator and an {@code @JsonUnwrapped} member
 * routes through a dedicated method whose creator-property ([databind#5971]) and
 * regular-property ([databind#5969]) branches did not check {@code visibleInView}.
 */
public class BuilderUnwrappedViewBypassTest extends DatabindTestUtil
{
    static class PublicView {}
    static class AdminView extends PublicView {}

    public static class Location {
        @JsonView(PublicView.class)
        public String city;
    }

    @JsonDeserialize(builder = Account.Builder.class)
    public static class Account {
        public final String name;
        public final String secret;
        public final String password;
        public final Location location;

        private Account(Builder b) {
            this.name = b.name;
            this.secret = b.secret;
            this.password = b.password;
            this.location = b.location;
        }

        @JsonPOJOBuilder(withPrefix = "")
        public static class Builder {
            private String name, secret, password;
            private Location location;

            // Creator parameter "secret" is view-restricted -> creator-property
            // branch ([databind#5971]).
            @JsonCreator
            public Builder(@JsonProperty("name") @JsonView(PublicView.class) String n,
                    @JsonProperty("secret") @JsonView(AdminView.class) String s) {
                this.name = n; this.secret = s;
            }

            // Non-creator, view-restricted property -> regular-property
            // buffering branch ([databind#5969]).
            @JsonView(AdminView.class)
            public Builder password(String p) { this.password = p; return this; }

            // Forces the unwrapped property-based-creator code path
            @JsonView(PublicView.class)
            @JsonUnwrapped
            public Builder location(Location l) { this.location = l; return this; }

            public Account build() { return new Account(this); }
        }
    }

    private final ObjectMapper MAPPER = newJsonMapper();

    // Negative control: AdminView populates everything.
    @Test
    public void testAdminView_negativeControl() throws Exception {
        Account result = MAPPER.readerWithView(AdminView.class)
                .forType(Account.class)
                .readValue("{\"name\":\"alice\",\"password\":\"pw\",\"secret\":\"sssh\",\"city\":\"NY\"}");
        assertEquals("alice", result.name);
        assertEquals("sssh", result.secret);
        assertEquals("pw", result.password);
        assertNotNull(result.location);
        assertEquals("NY", result.location.city);
    }

    // Under PublicView the @JsonView(AdminView) "password" must not be populated
    // via the regular-property buffering branch of the builder unwrapped path.
    @Test
    public void testRegularPropertyHonorsViewInBuilderUnwrappedPath() throws Exception {
        Account result = MAPPER.readerWithView(PublicView.class)
                .forType(Account.class)
                .readValue("{\"name\":\"alice\",\"password\":\"BYPASS\",\"city\":\"NY\"}");

        assertEquals("alice", result.name);
        assertNotNull(result.location);
        assertEquals("NY", result.location.city);
        assertNull(result.password,
                "[databind#5969] @JsonView(AdminView) builder property was populated in PublicView " +
                "via the unwrapped property-based-creator path. password = " + result.password);
    }

    // Under PublicView the @JsonView(AdminView) creator parameter "secret" must
    // not be populated via the creator-property branch of the builder unwrapped path.
    @Test
    public void testCreatorPropertyHonorsViewInBuilderUnwrappedPath() throws Exception {
        Account result = MAPPER.readerWithView(PublicView.class)
                .forType(Account.class)
                .readValue("{\"name\":\"alice\",\"secret\":\"BYPASS\",\"city\":\"NY\"}");

        assertEquals("alice", result.name);
        assertNotNull(result.location);
        assertEquals("NY", result.location.city);
        assertNull(result.secret,
                "[databind#5971] @JsonView(AdminView) builder creator parameter was populated in PublicView " +
                "via the unwrapped property-based-creator path. secret = " + result.secret);
    }
}
