package com.carbon.carbondet.security.oauth2;

import com.carbon.carbondet.entity.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Custom OpenID Connect (OIDC) user service for Google OAuth2 login.
 * Handles user provisioning and role preservation for OIDC authentication flows.
 */
@Service
public class CustomOidcUserService extends OidcUserService {

    private static final Logger log = LoggerFactory.getLogger(CustomOidcUserService.class);

    private final CustomOAuth2UserService customOAuth2UserService;

    public CustomOidcUserService(CustomOAuth2UserService customOAuth2UserService) {
        this.customOAuth2UserService = customOAuth2UserService;
    }

    @Override
    @Transactional
    public OidcUser loadUser(OidcUserRequest userRequest) throws OAuth2AuthenticationException {
        log.debug("Loading OIDC user for registration: {}", userRequest.getClientRegistration().getRegistrationId());
        OidcUser oidcUser = super.loadUser(userRequest);
        return processOidcUser(userRequest, oidcUser);
    }

    public OidcUser processOidcUser(OidcUserRequest userRequest, OidcUser oidcUser) {
        OAuth2User processedUser = customOAuth2UserService.processOAuth2User(userRequest, oidcUser);
        if (processedUser instanceof CustomOAuth2User customOAuth2User) {
            User user = customOAuth2User.getUser();
            return new CustomOidcUser(user, oidcUser);
        }
        return oidcUser;
    }
}
