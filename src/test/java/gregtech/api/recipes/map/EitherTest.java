package gregtech.api.recipes.map;

import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EitherTest {

    @Test
    void leftSupportsTransformationsCallbacksOptionalsEqualityAndOrThrow() {
        Either<String, Integer> left = Either.left("ok");
        assertEquals(Optional.of("ok"), left.left());
        assertEquals(Optional.empty(), left.right());
        assertEquals("OK", left.map(String::toUpperCase, Object::toString));
        assertEquals(Either.left(2), left.mapLeft(String::length));
        assertEquals(left, left.mapRight(i -> i + 1));
        assertEquals(Either.left(2), left.mapBoth(String::length, i -> i + 1));
        assertEquals(Either.right("ok"), left.swap());
        assertEquals(Either.left("ok!"), left.flatMap(s -> Either.left(s + "!")));
        assertEquals("ok", left.orThrow());

        AtomicReference<String> seen = new AtomicReference<>();
        assertSame(left, left.ifLeft(seen::set).ifRight(i -> seen.set("bad")));
        assertEquals("ok", seen.get());
        assertEquals("Left[ok]", left.toString());
        assertEquals(left, left);
        assertEquals(left, Either.left("ok"));
        assertEquals(left.hashCode(), Either.left("ok").hashCode());
        assertNotEquals(left, Either.left("no"));
        assertNotEquals(left, Either.right("ok"));
        assertNotEquals(left, null);
    }

    @Test
    void rightSupportsTransformationsCallbacksOptionalsEqualityAndOrThrow() {
        Either<String, Integer> right = Either.right(42);
        assertEquals(Optional.empty(), right.left());
        assertEquals(Optional.of(42), right.right());
        assertEquals("42", right.map(s -> s, Object::toString));
        assertEquals(right, right.mapLeft(String::length));
        assertEquals(Either.right(43), right.mapRight(i -> i + 1));
        assertEquals(Either.right(43), right.mapBoth(String::length, i -> i + 1));
        assertEquals(Either.left(42), right.swap());
        assertEquals(right, right.flatMap(s -> Either.left(s + "!")));

        AtomicReference<Integer> seen = new AtomicReference<>();
        assertSame(right, right.ifLeft(s -> seen.set(-1)).ifRight(seen::set));
        assertEquals(42, seen.get());
        assertEquals("Right[42]", right.toString());
        assertEquals(right, right);
        assertEquals(right, Either.right(42));
        assertEquals(right.hashCode(), Either.right(42).hashCode());
        assertNotEquals(right, Either.right(99));
        assertNotEquals(right, Either.left(42));
        assertFalse(right.equals(null));

        RuntimeException strEx = assertThrows(RuntimeException.class, right::orThrow);
        assertEquals("42", strEx.getMessage());
        IllegalStateException cause = new IllegalStateException("boom");
        RuntimeException wrapped = assertThrows(RuntimeException.class, Either.<String, Throwable>right(cause)::orThrow);
        assertSame(cause, wrapped.getCause());
    }
}
