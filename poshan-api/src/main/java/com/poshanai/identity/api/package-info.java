/**
 * Web edge of identity. {@link com.poshanai.identity.api.CurrentUserMapper} is exposed so controllers of other
 * modules can turn the request's authentication into a {@code CurrentUser}.
 */
@org.springframework.modulith.NamedInterface("web")
package com.poshanai.identity.api;
