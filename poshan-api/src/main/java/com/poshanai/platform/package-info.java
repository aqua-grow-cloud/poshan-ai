/**
 * Cross-cutting technical concerns: security configuration, error responses, application settings.
 * Every module may depend on this one; it depends on no other module.
 */
@org.springframework.modulith.ApplicationModule(type = org.springframework.modulith.ApplicationModule.Type.OPEN)
package com.poshanai.platform;
