package tools.jackson.databind.views;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonView;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

/**
 * [databind#5971] (record-update path): @JsonView bypass for creator properties
 * when updating an existing Record instance.
 *
 * A {@code @JsonView(Admin)} component must not be overwritten from untrusted
 * JSON while updating under a less-privileged view; it has to retain the value
 * of the existing record.
 */
public class RecordUpdateViewBypassTest extends DatabindTestUtil
{
    static class PublicView {}
    static class AdminView extends PublicView {}

    public record User(
            @JsonView(PublicView.class) String name,
            @JsonView(AdminView.class) String role) {
    }

    private final ObjectMapper MAPPER = newJsonMapper();

    // Under PublicView the @JsonView(AdminView) "role" component
    // must retain its existing value, not be overwritten from JSON.
    @Test
    public void testCreatorPropertyHonorsViewOnRecordUpdate() throws Exception {
        User existing = new User("alice", "user");
        User result = MAPPER.readerWithView(PublicView.class)
                .forType(User.class)
                .withValueToUpdate(existing)
                .readValue("{\"role\":\"HACKED\"}");

        assertEquals("alice", result.name());
        assertEquals("user", result.role(),
                "[databind#5971] @JsonView(AdminView) record component was overwritten in PublicView " +
                "via the record-update path. role = " + result.role());
    }
}
