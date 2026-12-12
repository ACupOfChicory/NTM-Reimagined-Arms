package acup.gunfeel.nuke.client;

import java.util.Random;

import com.hbm.entity.effect.EntityNukeTorex;
import com.hbm.entity.effect.EntityNukeTorex.Cloudlet;
import com.hbm.entity.effect.EntityNukeTorex.TorexType;

import acup.gunfeel.nuke.MiniNukeCloud;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

/**
 * Client: a puff of a small nuclear blast's cloud ({@link MiniTorex}): it moves, is coloured and sized as 26.2's (NTM's
 * newer EntityNukeTorex.Cloudlet with the mod's colours), where 1.7.10's are those of a cloud of scale 1.5 drawn scaled.
 */
public final class MiniPuff extends Cloudlet {
    private static final double CONVECTION = 0.5, LIFT = 0.625, RING = 0.25;
    private static final float DARKEST = 0.15F;

    private final EntityNukeTorex torex;
    private final float reach;
    private float start = 1F, grow = 5F;
    private double mult = 1;
    private double red, green, blue, wasRed, wasGreen, wasBlue;
    // the motion worked out last
    private double x, y, z;

    MiniPuff(EntityNukeTorex torex, Random rand, double posX, double posY, double posZ, float angle, int life, TorexType type) {
        torex.super(posX, posY, posZ, angle, 0, life, type);
        this.torex = torex;
        reach = 0.3F + rand.nextFloat() * 0.7F;
        prevPosX = posX;
        prevPosY = posY;
        prevPosZ = posZ;
        colour();
        wasRed = red;
        wasGreen = green;
        wasBlue = blue;
    }

    /** a tick on, the cloud going at {@code speed} */
    void move(double speed) {
        if (++age > cloudletLife) isDead = true;
        prevPosX = posX;
        prevPosY = posY;
        prevPosZ = posZ;
        // the cloud is a turned shape: a puff's motion is worked out in its slice, then turned to the puff's angle
        double dx = torex.posX - posX, dz = torex.posZ - posZ, out = Math.sqrt(dx * dx + dz * dz);
        if (type == TorexType.STANDARD) {
            roll(out, torex.coreHeight, 1, CONVECTION);
            double cx = x, cy = y, cz = z;
            motion(dx, torex.posY + torex.convectionHeight - posY, dz, MathHelper.clamp_double(1 - (out - torex.torusWidth), 0, 1) * LIFT);
            double f = MathHelper.clamp_double((posY - torex.posY) / torex.coreHeight, 0, 1);
            motion(cx * f + x * (1 - f), cy * f + y * (1 - f), cz * f + z * (1 - f));
        } else if (type == TorexType.RING) roll(out, torex.coreHeight * 0.5, 0.25, RING);
        else motion(-dx, 0, -dz, torex.getScale() * 0.25);
        motionX = x;
        motionY = y;
        motionZ = z;
        posX += x * mult * speed;
        posY += y * mult * speed;
        posZ += z * mult * speed;
        colour();
    }

    // round the torus' tube at that height over the ground, {@code out} from its axis, at {@code roller} of its width
    private void roll(double out, double height, double roller, double speed) {
        if (out > torex.torusWidth * 2) {
            motion(0, 0, 0);
            return;
        }
        double dx = torex.torusWidth - out, dy = torex.posY + height - posY;
        double dist = Math.sqrt(dx * dx + dy * dy) / (torex.rollerSize * reach * roller) - 1;
        float turn = (float) ((1 - Math.exp(-dist)) * Math.PI * 0.5);
        double rx = -dx / dist, ry = -dy / dist;
        float sin = MathHelper.sin(turn), cos = MathHelper.cos(turn);
        motion(dx + rx * cos + ry * sin, dy + ry * cos - rx * sin, 0, speed);
        double mx = x, mz = z;
        sin = MathHelper.sin(angle);
        cos = MathHelper.cos(angle);
        x = mx * cos + mz * sin;
        z = mz * cos - mx * sin;
    }

    private void motion(double x, double y, double z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    private void motion(double x, double y, double z, double speed) {
        double sq = x * x + y * y + z * z;
        double k = sq < 1e-8 ? 0 : speed / Math.sqrt(sq);
        motion(x * k, y * k, z * k);
    }

    private void colour() {
        wasRed = red;
        wasGreen = green;
        wasBlue = blue;
        double dx = torex.posX - posX, dy = torex.posY + torex.coreHeight - posY, dz = torex.posZ - posZ;
        double col = 2 / Math.max((dx * dx + dy * dy + dz * dz) / (type == TorexType.SHOCK ? torex.heat * 3 : torex.heat), 1);
        boolean bale = MiniNukeCloud.bale(torex);
        red = MiniNukeCloud.red(bale, col);
        green = MiniNukeCloud.green(bale, col);
        blue = MiniNukeCloud.blue(bale, col);
    }

    @Override
    public Vec3 getInterpPos(float part) {
        return Vec3.createVectorHelper(prevPosX + (posX - prevPosX) * part, prevPosY + (posY - prevPosY) * part, prevPosZ + (posZ - prevPosZ) * part);
    }

    // NTM's renderer takes it times the puff's brightness: what comes out is 26.2's, kept off black
    @Override
    public Vec3 getInterpColor(float part) {
        float bright = 0.75F * colorMod;
        double grey = type == TorexType.RING ? 0.05 : 0;
        return Vec3.createVectorHelper(shown(wasRed + (red - wasRed) * part + grey, bright), shown(wasGreen + (green - wasGreen) * part + grey, bright),
                shown(wasBlue + (blue - wasBlue) * part + grey, bright));
    }

    private static double shown(double c, float bright) {
        return MathHelper.clamp_float((float) c * bright, DARKEST, 1F) / bright;
    }

    @Override
    public float getAlpha() {
        return MathHelper.clamp_float((1F - (float) age / cloudletLife) * torex.getAlpha(), 0.0001F, 1F);
    }

    @Override
    public float getScale() {
        return start + (float) age / cloudletLife * grow;
    }

    @Override
    public Cloudlet setScale(float start, float grow) {
        this.start = start;
        this.grow = grow;
        return this;
    }

    @Override
    public Cloudlet setMotion(double mult) {
        this.mult = mult;
        return this;
    }
}
