package company.aura.erp.security;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "app.cookie")
public class AuthCookieProperties {

    private String name = "access_token";
    private boolean secure = true;
    private String sameSite = "None";
    private long maxAgeSeconds = 86400;
}
