## Purpose

Which component a counted library is judged in, so that an exception scoped to components applies. Scopes, coordinates and the order of verdicts are unchanged.

## ADDED Requirements

### Requirement: A library is judged in its component

The service SHALL pass the inventory's component to the license policy with every counted library, and every counted library SHALL carry the reason of the exception that allowed it, or none.

#### Scenario: Exception for the component

- **WHEN** the inventory is of `dashboard-plugin`, and an exception for `dashboard-plugin` allows `pkg:golang/github.com/grafana/alerting@v0.0.0-1`
- **THEN** the library's verdict is `ALLOWED` and it carries the exception's reason

#### Scenario: Internal library matching an exception

- **WHEN** a library marked ours matches an exception
- **THEN** its verdict is `INTERNAL`
