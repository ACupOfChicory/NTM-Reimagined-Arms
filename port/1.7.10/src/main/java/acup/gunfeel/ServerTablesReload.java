package acup.gunfeel;

/** ntm-gunfeel-server.properties read again now (ReaimTimes.reloadNow, core): the gun table too (and the bullet rules). */
final class ServerTablesReload implements ReaimTimes.Reload {
    @Override
    public void reloadNow() {
        BalanceGunsBase.reloadNow();
        BulletRuleText.reloadNow();
    }
}
