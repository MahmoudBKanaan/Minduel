/**
 * Defines Minduel's mandatory dependency direction.
 *
 * <p>API adapters may depend on application services; application services may depend on the
 * domain; the domain must remain independent. Infrastructure adapters implement and depend on
 * ports owned by the domain. Domain code must never depend on API, configuration, or
 * infrastructure code.
 */
package com.minduel.common.architecture;
