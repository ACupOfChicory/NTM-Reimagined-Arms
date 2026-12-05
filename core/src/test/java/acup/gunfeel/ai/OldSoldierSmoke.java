package acup.gunfeel.ai;

final class OldSoldierSmoke {
    static <B extends AiBotBase, S, V> boolean smoke(AiSmokeBase.Staff<B, S, V> staff, S self, B bot, Object level, V threat, long tick) {
        if (!staff.on() || bot.smokes <= 0 || staff.swims(bot)) return staff.noSmoke(0);
        if (!staff.ready()) return staff.noSmoke(1);
        if (!staff.enabled()) return staff.noSmoke(2);
        double dx = staff.x(threat) - bot.body.x(), dz = staff.z(threat) - bot.body.z(), d = Math.hypot(dx, dz);
        if (d < AiSmokeBase.NEAR || tick - staff.lastSmoke(self) < AiSmokeBase.GAP) return staff.noSmoke(3);
        java.util.Collection<B> s = staff.squad(bot);
        if (s != null) for (B o : s)
            if (o != bot) {
                S os = staff.soldier(o);
                if (os != null && tick - staff.lastSmoke(os) < AiSmokeBase.GAP) return staff.noSmoke(3);
            }
        if (!staff.mayPlan(level, tick)) return staff.noSmoke(4);
        double r = AiSmokeBase.aim(d);
        Object th = staff.plan(level, bot, staff.vector(bot.body.x() + dx / d * r, bot.body.y(), bot.body.z() + dz / d * r));
        if (th == null) return staff.noSmoke(5);
        staff.toss(level, bot, th);
        bot.smokes--;
        staff.keepSmokes(bot);
        staff.lastSmoke(self, tick);
        staff.throwUntil(self, tick + staff.throwTicks());
        staff.smoked(self);
        staff.say(level, bot, tick);
        return true;
    }

    /**
     * A smoke grenade onto the far bank of a river its squad crosses (AiCrossing): thrown as hard as the way there needs,
     * if one is left and it may throw now. Whether it threw.
     */
    static <B extends AiBotBase, S, V> boolean smokeOver(AiSmokeBase.Staff<B, S, V> staff, S self, B bot, Object level, V at, long tick) {
        if (!staff.on() || bot.smokes <= 0 || staff.swims(bot) || !staff.ready() || !staff.enabled()) return false;
        if (tick < staff.throwUntil(self) || staff.reloading(bot) || !staff.mayPlan(level, tick)) return false;
        double force = staff.force(Math.hypot(staff.x(at) - bot.body.x(), staff.z(at) - bot.body.z()));
        Object th = staff.plan(level, bot, at, force);
        if (th == null) return false;
        staff.toss(level, bot, th, force);
        bot.smokes--;
        staff.keepSmokes(bot);
        staff.lastSmoke(self, tick);
        staff.throwUntil(self, tick + staff.throwTicks());
        staff.smoked(self);
        staff.ceaseFire(bot);
        staff.say(level, bot, tick);
        staff.event(self, bot, tick, "smoke onto the far bank for its wave");
        return true;
    }

}
