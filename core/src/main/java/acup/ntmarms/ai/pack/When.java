package acup.ntmarms.ai.pack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.google.gson.JsonObject;

/**
 * A raid's conditions: a tree of them, all of one block together, "any_of", "all_of" and "not" round further blocks. Each
 * is a {@link Condition} by its name in {@link Conditions}. {@link #test} asks the cheap ones first and stops at the
 * first that is not so; {@link #explain} asks every one, as the author wrote them.
 */
public final class When {
    /** a day of the game's, ticks */
    public static final long DAY = 24000;

    /** one line of {@link #explain}: how deep in the tree, whether it is so, the condition and what it wants, what is so */
    public record Line(int depth, boolean ok, String wanted, String now) {
    }

    private interface Node {
        boolean test(Facts f);

        boolean explain(Facts f, int depth, List<Line> out);

        int cost();
    }

    private record Leaf(Condition is) implements Node {
        @Override
        public int cost() {
            return is.cost();
        }

        @Override
        public boolean test(Facts f) {
            return is.test(f);
        }

        @Override
        public boolean explain(Facts f, int depth, List<Line> out) {
            boolean ok = is.test(f);
            out.add(new Line(depth, ok, is.wanted(), is.now(f)));
            return ok;
        }
    }

    private enum Join {
        ALL("all of"), ANY("any of"), NOT("not");

        final String words;

        Join(String words) {
            this.words = words;
        }
    }

    private static final class Block implements Node {
        final Join join;
        final List<Node> asWritten, cheapFirst;
        final int cost;

        Block(Join join, List<Node> nodes) {
            this.join = join;
            this.asWritten = List.copyOf(nodes);
            List<Node> sorted = new ArrayList<>(nodes);
            sorted.sort(Comparator.comparingInt(Node::cost));
            this.cheapFirst = List.copyOf(sorted);
            int c = 0;
            for (Node n : nodes) c = Math.max(c, n.cost());
            this.cost = c;
        }

        @Override
        public int cost() {
            return cost;
        }

        private boolean joined(Facts f) {
            for (Node n : cheapFirst) if (n.test(f) == (join == Join.ANY)) return join == Join.ANY;
            return join != Join.ANY;
        }

        @Override
        public boolean test(Facts f) {
            return joined(f) != (join == Join.NOT);
        }

        @Override
        public boolean explain(Facts f, int depth, List<Line> out) {
            int at = out.size();
            boolean all = true, any = false;
            for (Node n : asWritten) {
                boolean ok = n.explain(f, depth + 1, out);
                all &= ok;
                any |= ok;
            }
            boolean ok = join == Join.ANY ? any : join == Join.NOT ? !all : all;
            // the outermost block is the raid's own: its conditions stand by themselves
            if (depth >= 0) out.add(at, new Line(depth, ok, join.words, ""));
            return ok;
        }
    }

    /** no conditions: at any time */
    public static final When ALWAYS = new When(new Block(Join.ALL, List.of()));

    private final Block root;

    private When(Block root) {
        this.root = root;
    }

    public boolean test(Facts f) {
        return root.test(f);
    }

    /** every condition with what is so now, into out; whether they hold together */
    public boolean explain(Facts f, List<Line> out) {
        return root.explain(f, -1, out);
    }

    static When read(PackReader r, PackKnown known) {
        return new When(block(r, Join.ALL, known));
    }

    private static Block block(PackReader r, Join join, PackKnown known) {
        List<Node> out = new ArrayList<>();
        for (String key : r.names()) {
            switch (key) {
                case "any_of" -> blocks(r, out, key, Join.ANY, known);
                case "all_of" -> blocks(r, out, key, Join.ALL, known);
                case "not" -> {
                    PackReader not = r.object(key, "a block of conditions, { \"raining\": true }");
                    if (not != null) out.add(block(not, Join.NOT, known));
                }
                default -> {
                    Condition.Type type = Conditions.of(key);
                    if (type == null) {
                        // one misspelt and left out would let the raid come when it must not: the raid waits for the fix
                        List<String> names = new ArrayList<>(Conditions.names());
                        names.addAll(List.of("any_of", "all_of", "not"));
                        r.error(key, "there is no such condition" + PackReader.maybe(key, names));
                        continue;
                    }
                    String why = known.condition(key);
                    if (why != null) {
                        r.error(key, why);
                        continue;
                    }
                    Condition c = type.read(r, key);
                    if (c != null) out.add(new Leaf(c));
                    else if (!r.sink.failed) r.error(key, "is empty");
                }
            }
        }
        return new Block(join, out);
    }

    private static void blocks(PackReader r, List<Node> out, String key, Join join, PackKnown known) {
        List<Block> of = r.list(key, (at, e) -> {
            if (e.isJsonObject()) return block(new PackReader(r.sink, at, (JsonObject) e), Join.ALL, known);
            r.sink.error(at, "expected a block of conditions, { \"raining\": true }, got " + PackReader.shown(e));
            return null;
        });
        if (of == null) return;
        if (of.isEmpty() && !r.sink.failed) r.error(key, "expected a list of at least one block of conditions");
        out.add(new Block(join, new ArrayList<Node>(of)));
    }
}
