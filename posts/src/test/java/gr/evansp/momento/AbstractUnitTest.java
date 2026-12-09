package gr.evansp.momento;

import java.util.Locale;
import java.util.ResourceBundle;
import java.util.UUID;

/** Shared constants for tests. */
public abstract class AbstractUnitTest {

  /** Authorization header of the logged-in user. */
  protected static final String AUTHORIZATION = "Bearer valid-token";

  /** Authorization header of a second user. */
  protected static final String OTHER_AUTHORIZATION = "Bearer other-valid-token";

  protected static final UUID USER_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

  protected static final UUID OTHER_USER_ID =
      UUID.fromString("22222222-2222-2222-2222-222222222222");

  protected static final String ASSET_FILE_NAME =
      "fb2ae93f-4c57-45dd-adce-8a9194b62254-fcdcc20a.png";

  /** Validation Messages. */
  protected static final ResourceBundle VALIDATION_MESSAGES =
      ResourceBundle.getBundle("ValidationMessages", Locale.getDefault());
}
