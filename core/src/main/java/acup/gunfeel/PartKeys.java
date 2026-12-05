package acup.gunfeel;

import java.util.*;

final class PartKeys extends HashMap<List<Object>,Integer> {
    // what a drawing lambda holds: the objects it draws from (model, mesh: not numbers such as light or a group, not
    // the cut planes, which change as the part moves) and the cut planes. known = its fields could be read
    record Captured(List<Object> from, float[][] planes, boolean known) {
    }

    interface Fields<F> {
        boolean skip(F field);
        Object get(F field, Object lambda) throws Throwable;
    }

    static <F> Captured captured(Object lambda, F[] fields, Fields<F> access) {
        if (fields == null) return new Captured(List.of(), null, false);
        List<Object> from = new ArrayList<>();
        float[][] planes = null;
        try {
            for (F field : fields) {
                if (access.skip(field)) continue;
                Object v = access.get(field, lambda);
                if (v instanceof float[][] fp) planes = fp;
                else if (v != null && !(v instanceof Number) && !v.getClass().isArray()) from.add(new Same(v));
            }
        } catch (Throwable t) {
            return new Captured(List.of(), null, false);
        }
        return new Captured(from, planes, true);
    }

    // compared by identity: the same model object
    private record Same(Object o) {
        @Override
        public boolean equals(Object other) {
            return other instanceof Same s && s.o == o;
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(o);
        }
    }


    int number(Object type, Class<?> code, List<Object> from) {
        List<Object> sig = new ArrayList<>();
        sig.add(type);
        sig.add(code);
        sig.addAll(from);
        return merge(sig, 1, Integer::sum) - 1;
    }
}

