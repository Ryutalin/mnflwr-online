import wtf.opal.client.feature.extension.Extension;
import wtf.opal.client.feature.module.setting.impl.number.NumberSetting;
import wtf.opal.event.impl.game.player.movement.PreMovementPacketEvent;
import wtf.opal.event.subscriber.Subscribe;

import static wtf.opal.client.Constants.mc;

public final class NoFall extends Extension {

    private final NumberSetting distance = new NumberSetting("Distance", 2.5, 1.0, 3.0, 0.1);

    private double last;

    public NoFall() {
        super("No Fall", "Spoofs on-ground while falling so the server resets fall damage", null);
        registerSettings(distance);
    }

    @Override
    protected void onEnable() {
        super.onEnable();
        last = 0.0D;
    }

    @Subscribe
    private void onPacket(final PreMovementPacketEvent event) {
        if (mc.player == null || mc.level == null) return;

        final double fall = mc.player.fallDistance;
        if (mc.player.onGround() || fall <= 0.0D) {
            last = 0.0D;
            return;
        }

        if (fall - last >= distance.getValue()) {
            event.setOnGround(true);
            last = fall;
        }
    }
}
