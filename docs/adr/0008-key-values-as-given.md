# 0008. md.Key keeps its values as given, without defensive copies

- Date: 2026-12-09
- Status: Accepted

## Context

`md.Key`, a key of one or more values, maps and sorts records by several
columns. `Value` is mutable, and a key whose values change after it goes into
a hash map is lost in it. The first version copied its values at creation
and on every read to stay immutable.

## Decision

The key keeps the values and the array it is given, with no copies, as
`Record` does. Changing them is an error of the programmer, documented, not
guarded. The hash code is computed once. Keys are never empty and hold no
null references; null values are accepted. Equality is value by value; the
order is value by value, then the shorter first.

## Alternatives considered

- **Defensive copies** at creation and on read: correct in theory, but keys
  are used in very performant loops, where copying breaks performance.

## Consequences

- Code must not modify a value it put in a key.
- Whether `Value` itself should become immutable is an open question the
  author wants to discuss before using its setters further.
