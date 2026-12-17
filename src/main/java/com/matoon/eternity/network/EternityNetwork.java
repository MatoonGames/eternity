package com.matoon.eternity.network;

import com.matoon.eternity.Eternity;
import com.matoon.eternity.stones.network.MsgMindControlAct;
import com.matoon.eternity.stones.network.MsgMindControlAura;
import com.matoon.eternity.stones.network.MsgMindControlEntries;
import com.matoon.eternity.stones.network.MsgMindControlLock;
import com.matoon.eternity.stones.network.MsgMindControlMenu;
import com.matoon.eternity.stones.network.MsgMindControlResistance;
import com.matoon.eternity.stones.network.MsgMindControlResult;
import com.matoon.eternity.stones.network.MsgPowerUp;
import com.matoon.eternity.stones.network.MsgSnapEffect;
import com.matoon.eternity.stones.network.MsgScars;
import com.matoon.eternity.stones.network.MsgTimeStoneCharge;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

/**
 * Packets flow server to client, with a few exceptions: {@link MsgTearRift}, where a
 * player asks for a Rift Gate, {@link MsgStrikeComet} and {@link MsgStrikeTribunal},
 * swings at things too big for vanilla's reach, {@link MsgTribunalAnswer}, an answer to
 * the Living Tribunal, {@link MsgInBetweenerAct}, whatever a visitor says or does in
 * front of the In-Betweener, {@link MsgArmorCommand}, whatever the pilot of the Destroyer Armor
 * asks of it, and {@link MsgSpearStrike}, a spear thrust beyond a sword's reach. The server re-checks
 * every part of those requests, so a modified client cannot forge its way to
 * anything it could not do legitimately.
 */
public final class EternityNetwork {

    public static final SimpleNetworkWrapper CHANNEL = NetworkRegistry.INSTANCE.newSimpleChannel(Eternity.MODID);

    private EternityNetwork() {
    }

    public static void init() {
        ClientBound handler = new ClientBound();
        int id = 0;
        CHANNEL.registerMessage(handler, MsgPresence.class, id++, Side.CLIENT);
        CHANNEL.registerMessage(handler, MsgRift.class, id++, Side.CLIENT);
        CHANNEL.registerMessage(handler, MsgOmen.class, id++, Side.CLIENT);
        CHANNEL.registerMessage(handler, MsgCue.class, id++, Side.CLIENT);
        CHANNEL.registerMessage(handler, MsgFinale.class, id++, Side.CLIENT);
        CHANNEL.registerMessage(handler, MsgRelicTarget.class, id++, Side.CLIENT);
        CHANNEL.registerMessage(handler, MsgOpenRiftGate.class, id++, Side.CLIENT);
        CHANNEL.registerMessage(new MsgTearRift.Handler(), MsgTearRift.class, id++, Side.SERVER);
        CHANNEL.registerMessage(handler, MsgComet.class, id++, Side.CLIENT);
        CHANNEL.registerMessage(new MsgStrikeComet.Handler(), MsgStrikeComet.class, id++, Side.SERVER);
        CHANNEL.registerMessage(handler, MsgTribunal.class, id++, Side.CLIENT);
        CHANNEL.registerMessage(new MsgTribunalAnswer.Handler(), MsgTribunalAnswer.class, id++, Side.SERVER);
        CHANNEL.registerMessage(handler, MsgTribunalFx.class, id++, Side.CLIENT);
        CHANNEL.registerMessage(new MsgStrikeTribunal.Handler(), MsgStrikeTribunal.class, id++, Side.SERVER);
        CHANNEL.registerMessage(handler, MsgInBetweener.class, id++, Side.CLIENT);
        CHANNEL.registerMessage(new MsgInBetweenerAct.Handler(), MsgInBetweenerAct.class, id++, Side.SERVER);
        CHANNEL.registerMessage(new MsgArmorCommand.Handler(), MsgArmorCommand.class, id++, Side.SERVER);
        CHANNEL.registerMessage(new MsgSpearStrike.Handler(), MsgSpearStrike.class, id++, Side.SERVER);
        CHANNEL.registerMessage(new MsgArmorButton.Handler(), MsgArmorButton.class, id++, Side.SERVER);
        CHANNEL.registerMessage(handler, MsgGrandmaster.class, id++, Side.CLIENT);
        CHANNEL.registerMessage(new MsgGrandmasterAct.Handler(), MsgGrandmasterAct.class, id++, Side.SERVER);
        CHANNEL.registerMessage(handler, MsgStory.class, id++, Side.CLIENT);
        CHANNEL.registerMessage(new MsgStoryAct.Handler(), MsgStoryAct.class, id++, Side.SERVER);
        // The stones' own powers (com.matoon.eternity.stones). Registered even while Beyonder runs them instead, so
        // both sides always agree on the ids.
        CHANNEL.registerMessage(handler, MsgTimeStoneCharge.class, id++, Side.CLIENT);
        CHANNEL.registerMessage(handler, MsgPowerUp.class, id++, Side.CLIENT);
        CHANNEL.registerMessage(handler, MsgSnapEffect.class, id++, Side.CLIENT);
        CHANNEL.registerMessage(handler, MsgScars.class, id++, Side.CLIENT);
        CHANNEL.registerMessage(handler, MsgMindControlEntries.class, id++, Side.CLIENT);
        CHANNEL.registerMessage(handler, MsgMindControlAura.class, id++, Side.CLIENT);
        CHANNEL.registerMessage(handler, MsgMindControlLock.class, id++, Side.CLIENT);
        CHANNEL.registerMessage(handler, MsgMindControlMenu.class, id++, Side.CLIENT);
        CHANNEL.registerMessage(handler, MsgMindControlResistance.class, id++, Side.CLIENT);
        CHANNEL.registerMessage(handler, MsgMindControlResult.class, id++, Side.CLIENT);
        CHANNEL.registerMessage(new MsgMindControlAct.Handler(), MsgMindControlAct.class, id++, Side.SERVER);
        CHANNEL.registerMessage(handler, MsgGauntletFight.class, id++, Side.CLIENT);
        CHANNEL.registerMessage(handler, MsgFellowship.class, id++, Side.CLIENT);
        CHANNEL.registerMessage(new MsgFellowshipAct.Handler(), MsgFellowshipAct.class, id++, Side.SERVER);
        // Synthezoids. MsgSynthBody has its own handler (it files the body in soul.Bodies.CLIENT, then hands it to the
        // proxy); the other client-bound ones go to the proxy, handled by the GUI agent.
        CHANNEL.registerMessage(new MsgSynthBody.Handler(), MsgSynthBody.class, id++, Side.CLIENT);
        CHANNEL.registerMessage(handler, MsgSynthMenu.class, id++, Side.CLIENT);
        CHANNEL.registerMessage(new MsgSynthAct.Handler(), MsgSynthAct.class, id++, Side.SERVER);
        CHANNEL.registerMessage(new MsgSynthProgram.Handler(), MsgSynthProgram.class, id++, Side.SERVER);
        CHANNEL.registerMessage(handler, MsgSynthSelf.class, id++, Side.CLIENT);
        CHANNEL.registerMessage(new MsgSynthSelfAct.Handler(), MsgSynthSelfAct.class, id++, Side.SERVER);
        CHANNEL.registerMessage(handler, MsgOpenGuide.class, id++, Side.CLIENT);
        CHANNEL.registerMessage(handler, MsgConfig.class, id++, Side.CLIENT);
    }

    public static void sendToServer(IMessage message) {
        CHANNEL.sendToServer(message);
    }

    public static void send(IMessage message, EntityPlayerMP player) {
        CHANNEL.sendTo(message, player);
    }

    public static void sendToDimension(IMessage message, int dimension) {
        CHANNEL.sendToDimension(message, dimension);
    }

    public static void sendToAll(IMessage message) {
        CHANNEL.sendToAll(message);
    }

    public static void sendAround(IMessage message, int dimension, double x, double y, double z, double range) {
        CHANNEL.sendToAllAround(message, new NetworkRegistry.TargetPoint(dimension, x, y, z, range));
    }

    /** Hands every message to the proxy, which only acts on the physical client. */
    public static class ClientBound implements IMessageHandler<IMessage, IMessage> {
        @Override
        public IMessage onMessage(IMessage message, MessageContext ctx) {
            Eternity.proxy.receive(message);
            return null;
        }
    }
}
