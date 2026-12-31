package acup.ntmarms.ai;

/**
 * A mob the mob AI drives, as the mob knows it (mixins.early.MixinAiMob on EntityLiving): it runs the game's newer AI
 * (goals, navigation, its legs) whatever its kind asks (NTM's test dummy asks for the old), and its legs and jump are
 * the mod's; what its body does (AiPose).
 */
public interface AiMob {
    void ntmarms$setAi(boolean on);

    boolean ntmarms$ai();

    void ntmarms$setMoveHelper(net.minecraft.entity.ai.EntityMoveHelper legs);

    void ntmarms$setJumpHelper(net.minecraft.entity.ai.EntityJumpHelper jump);

    void ntmarms$setNavigator(net.minecraft.pathfinding.PathNavigate navigator);

    /** its pose for the clients (AiPose), null for none */
    @org.jspecify.annotations.Nullable AiPose ntmarms$pose();

    void ntmarms$setPose(AiPose pose);
}
