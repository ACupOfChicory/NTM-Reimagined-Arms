package acup.gunfeel.gl54;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

// Where the GL-54 is in the hand of a player seen from the side (F5, another player), in the axes of the world from the
// player's feet: the game's own chain (the body turned, the arm of a drawn bow, the item in the hand, the item model's display),
// counted instead of caught as it is drawn, so it is there for a player out of the picture too. 26.2's and 1.21.1's alike.
public final class Gl54Held {
    public static final String RESOURCE = "/assets/ntmgunfeel/models/item/gun_gl54_base.json";
    private static final float PIXEL = 1F / 16F, DEG = (float) (Math.PI / 180.0), PI = (float) Math.PI;
    // the player renderer's: the model's size, and its height over the feet
    private static final float MODEL = 0.9375F, HEIGHT = 1.501F;

    // The one who holds it as this frame has them (degrees; pitch down +). head: the head's turn from the body's; swim: how far into
    // the lying pose (0..1), lie: the turn the body lies at, crawling: the pose is the lying one; walk, age: the steps' and the
    // idle sway's clocks
    public record Stance(float body, float head, float pitch, boolean left, boolean slim, boolean crouching, float swim, float lie,
            boolean crawling, float walk, float age, float scale) {
        public static Stance standing(float yaw, float pitch) {
            return new Stance(yaw, 0F, pitch, false, false, false, 0F, -90F, false, 0F, 0F, 1F);
        }
    }

    // the item model's display in a hand: turn in degrees, shift in pixels
    public record Display(float[] turn, float[] shift, float[] scale) {
    }

    private static volatile Display[] loaded;

    private Gl54Held() {
    }

    // the mod's own item model: right hand, left hand; none when it is missing
    private static Display[] displays() {
        Display[] d = loaded;
        if (d == null) {
            try (InputStream in = Gl54Held.class.getResourceAsStream(RESOURCE)) {
                d = in == null ? new Display[2] : parse(new InputStreamReader(in, StandardCharsets.UTF_8));
            } catch (IOException | RuntimeException e) {
                d = new Display[2];
            }
            loaded = d;
        }
        return d;
    }

    public static Display[] parse(Reader reader) {
        JsonObject all = new JsonParser().parse(reader).getAsJsonObject().getAsJsonObject("display");
        return new Display[] {display(all.getAsJsonObject("thirdperson_righthand")), display(all.getAsJsonObject("thirdperson_lefthand"))};
    }

    private static Display display(JsonObject j) {
        return new Display(three(j.getAsJsonArray("rotation")), three(j.getAsJsonArray("translation")), three(j.getAsJsonArray("scale")));
    }

    private static float[] three(JsonArray a) {
        return new float[] {a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat()};
    }

    // the gun's model (x left, y up, z forward) to the world's axes from the feet; null without the item model
    public static Matrix4f gun(Stance s) {
        Display d = displays()[s.left ? 1 : 0];
        return d == null ? null : gun(s, d);
    }

    static Matrix4f gun(Stance s, Display d) {
        float side = s.left ? -1F : 1F;
        Matrix4f m = new Matrix4f();
        // the body: PlayerRenderer (AvatarRenderer), LivingEntityRenderer
        if (s.crouching) m.translate(0F, -2F * PIXEL * s.scale, 0F);
        m.scale(s.scale).rotateY((180F - s.body) * DEG);
        if (s.swim > 0F) {
            m.rotateX(s.lie * s.swim * DEG);
            if (s.crawling) m.translate(0F, -1F, 0.3F);
        }
        m.scale(-MODEL, -MODEL, MODEL).translate(0F, -HEIGHT, 0F);
        // the arm: HumanoidModel, BOW_AND_ARROW (NTM's pose of a gun), crouching, the idle sway, lying
        float x = -PI / 2F + s.pitch * DEG, y = -0.1F * side + s.head * DEG, z = 0F;
        if (s.crouching) x += 0.4F;
        z += side * ((float) Math.cos(s.age * 0.09F) * 0.05F + 0.05F);
        x += side * (float) Math.sin(s.age * 0.067F) * 0.05F;
        if (s.swim > 0F) {
            float[] stroke = stroke(s.walk % 26F);
            x = mix(s.left, s.swim, x, stroke[0]);
            y = mix(s.left, s.swim, y, PI);
            z = mix(s.left, s.swim, z, PI - side * stroke[1]);
        }
        m.translate((s.slim ? -4.5F : -5F) * side * PIXEL, (s.crouching ? 5.2F : 2F) * PIXEL, 0F);
        m.rotate(new Quaternionf().rotationZYX(z, y, x));
        // the hand: ItemInHandLayer
        m.rotateX(-PI / 2F).rotateY(PI).translate(side * PIXEL, 2F * PIXEL, -10F * PIXEL);
        // the item model's display (ItemTransform): a left hand's is told as a right one's and mirrored
        m.translate(side * d.shift[0] * PIXEL, d.shift[1] * PIXEL, d.shift[2] * PIXEL);
        m.rotate(new Quaternionf().rotationXYZ(d.turn[0] * DEG, side * d.turn[1] * DEG, side * d.turn[2] * DEG));
        return m.scale(d.scale[0], d.scale[1], d.scale[2]).translate(-0.5F, -0.5F, -0.5F);
    }

    // the swimmer's arm at this point of its stroke (HumanoidModel): the turn up, and how far off the straight one aside
    private static float[] stroke(float at) {
        if (at < 14F) return new float[] {0F, 1.8707964F * (-65F * at + at * at) / (-65F * 14F + 14F * 14F)};
        if (at < 22F) {
            float f = (at - 14F) / 8F;
            return new float[] {PI / 2F * f, 1.8707964F * (1F - f)};
        }
        return new float[] {PI / 2F * (1F - (at - 22F) / 4F), 0F};
    }

    // the game turns the left arm the short way round, the right one straight from number to number
    private static float mix(boolean shortWay, float f, float from, float to) {
        float d = to - from;
        if (shortWay) {
            d %= 2F * PI;
            if (d < -PI) d += 2F * PI;
            if (d >= PI) d -= 2F * PI;
        }
        return from + f * d;
    }
}
