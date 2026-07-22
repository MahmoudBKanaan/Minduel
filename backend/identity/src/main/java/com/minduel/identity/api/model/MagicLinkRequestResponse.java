package com.minduel.identity.api.model;

import javax.annotation.processing.Generated;

@Generated("minduel-openapi-contract")
public record MagicLinkRequestResponse(boolean accepted, int cooldownSeconds) {}
