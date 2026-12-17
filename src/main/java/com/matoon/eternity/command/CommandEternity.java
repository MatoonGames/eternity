package com.matoon.eternity.command;

import com.matoon.eternity.EternityConfig;
import com.matoon.eternity.compat.Galacticraft;
import com.matoon.eternity.compat.InfinityStones;
import com.matoon.eternity.compat.Relics;
import com.matoon.eternity.entity.ArmorUpgrade;
import com.matoon.eternity.entity.EntityAdamWarlock;
import com.matoon.eternity.entity.EntityChampion;
import com.matoon.eternity.entity.EntityDestroyer;
import com.matoon.eternity.entity.EntityDestroyerArmor;
import com.matoon.eternity.entity.EntityEinherjar;
import com.matoon.eternity.entity.EntityEternity;
import com.matoon.eternity.entity.EntityGrandmaster;
import com.matoon.eternity.network.EternityNetwork;
import com.matoon.eternity.network.MsgOmen;
import com.matoon.eternity.network.MsgOpenGuide;
import com.matoon.eternity.world.ChampionData;
import com.matoon.eternity.world.ChampionDirector;
import com.matoon.eternity.world.CometData;
import com.matoon.eternity.world.CometDirector;
import com.matoon.eternity.world.Director;
import com.matoon.eternity.world.GrandmasterDirector;
import com.matoon.eternity.world.Kingstable;
import com.matoon.eternity.world.InBetweenerData;
import com.matoon.eternity.world.InBetweenerDirector;
import com.matoon.eternity.world.Nexus;
import com.matoon.eternity.world.RelicLedger;
import com.matoon.eternity.world.Tamarata;
import com.matoon.eternity.world.EternityData;
import com.matoon.eternity.world.NexusDirector;
import com.matoon.eternity.world.OdinsVault;
import com.matoon.eternity.world.VaultData;
import com.matoon.eternity.world.VaultDirector;
import com.matoon.eternity.world.TribunalData;
import com.matoon.eternity.world.TribunalDirector;
import lucraft.mods.lucraftcore.infinity.EnumInfinityStone;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.DamageSource;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.WorldServer;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Operator tools for testing and running servers. Eternity himself never speaks in chat. */
public class CommandEternity extends CommandBase {

    private static final String[] SUBCOMMANDS = {"guide", "config", "status", "summon", "travel", "hunt", "release", "omen", "stones", "relics", "wound", "slay", "doom", "restore", "recover", "reset", "comet", "tribunal", "nexus", "inbetweener", "warlock", "champion", "vault", "grandmaster", "story", "magusfight", "synths", "synthbeam", "synthprojection", "synthdensity", "synthmenu", "synth"};

    @Override
    public String getName() {
        return "eternity";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/eternity <guide [page|save]|config reload|status|summon|travel <dim>|hunt [player]|release|omen <1-6> [player]|stones [player]|relics [release <kind>]|wound <percent>|slay|doom [0-1]|restore|recover|reset|comet ...|tribunal ...|nexus [player]|inbetweener ...|warlock ...|champion ...|vault ...|grandmaster ...|story ...|synths [slot]|synthbeam [start|stop]|synthprojection|synthdensity <phase|dense>|synthmenu|synth <become <body> [stone]|leave|chip|status>>";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    /** Anyone may open the guide; everything else is for operators, checked in {@link #execute}. */
    @Override
    public boolean checkPermission(MinecraftServer server, ICommandSender sender) {
        return true;
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length == 0) {
            throw new WrongUsageException(getUsage(sender));
        }
        if ("guide".equals(args[0])) {
            EternityNetwork.send(new MsgOpenGuide(args.length > 1 ? String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length)) : ""), getCommandSenderAsPlayer(sender));
            return;
        }
        if (!sender.canUseCommand(getRequiredPermissionLevel(), getName())) {
            throw new CommandException("commands.generic.permission");
        }
        Director director = Director.INSTANCE;
        EternityData data = director.data();
        switch (args[0]) {
            case "config": {
                if (args.length < 2 || !"reload".equals(args[1])) {
                    throw new WrongUsageException("/eternity config reload");
                }
                try {
                    com.matoon.eternity.ConfigSync.reload();
                } catch (ReflectiveOperationException | RuntimeException e) {
                    throw new CommandException("Couldn't read config/eternity.cfg again: " + e);
                }
                reply(sender, "Read config/eternity.cfg again and sent it to everyone here. Dimension ids still need a restart.");
                break;
            }
            case "status": {
                EntityEternity body = director.body();
                reply(sender, "Phase " + data.phase + " in dimension " + data.dimension
                        + String.format(" at %.0f %.0f %.0f", data.x, data.y, data.z));
                reply(sender, String.format("Health %.1f%%, body %s, travelling %s, next rift in %ds",
                        data.health * 100F, body == null ? "dissolved" : "present (" + body.getState() + ")",
                        director.isTravelling(), Math.max(0, (data.nextRiftAt - data.clock) / 20)));
                if (data.target != null) {
                    reply(sender, "Hunting " + name(server, data.target) + " for " + Math.max(0, (data.huntUntil - data.clock) / 20) + "s more");
                }
                for (UUID id : data.marks.keySet()) {
                    EternityData.Mark mark = data.marks.get(id);
                    reply(sender, " - " + name(server, id) + ": " + InfinityStones.count(mark.everMask) + " stone types"
                            + (mark.encounterAt >= 0 ? ", arriving in " + (mark.encounterAt - data.clock) / 20 + "s" : ""));
                }
                break;
            }
            case "summon": {
                EntityPlayerMP player = getCommandSenderAsPlayer(sender);
                ensureAlive(data);
                director.startHunt(player, 5 * 1200);
                director.travel(destinationNear(player));
                reply(sender, "The sky opens.");
                break;
            }
            case "travel": {
                if (args.length < 2) {
                    throw new WrongUsageException("/eternity travel <dimension>");
                }
                ensureAlive(data);
                int dim = parseInt(args[1]);
                director.travel(new Director.Destination(dim, data.x, 140, data.z));
                reply(sender, "Eternity tears toward dimension " + dim + ".");
                break;
            }
            case "hunt": {
                EntityPlayerMP player = args.length > 1 ? getPlayer(server, sender, args[1]) : getCommandSenderAsPlayer(sender);
                ensureAlive(data);
                director.startHunt(player, 5 * 1200);
                reply(sender, "Eternity turns toward " + player.getName() + ".");
                break;
            }
            case "release": {
                if (data.phase == EternityData.Phase.HUNTING) {
                    data.phase = EternityData.Phase.ROAMING;
                    data.target = null;
                    data.markDirty();
                }
                reply(sender, "Eternity loses interest.");
                break;
            }
            case "omen": {
                if (args.length < 2) {
                    throw new WrongUsageException("/eternity omen <1-6> [player]");
                }
                int level = parseInt(args[1], 1, 6);
                EntityPlayerMP player = args.length > 2 ? getPlayer(server, sender, args[2]) : getCommandSenderAsPlayer(sender);
                EternityNetwork.send(new MsgOmen(level, level == 6 ? 400 : 0), player);
                break;
            }
            case "stones": {
                EntityPlayerMP player = args.length > 1 ? getPlayer(server, sender, args[1]) : getCommandSenderAsPlayer(sender);
                int held = InfinityStones.scan(player);
                StringBuilder line = new StringBuilder(player.getName()).append(" holds:");
                for (EnumInfinityStone stone : EnumInfinityStone.values()) {
                    if ((held & InfinityStones.bit(stone)) != 0) {
                        line.append(' ').append(stone.name().toLowerCase());
                    }
                }
                reply(sender, line.toString());
                break;
            }
            case "relics":
                relics(server, sender, args);
                break;
            case "wound": {
                if (args.length < 2) {
                    throw new WrongUsageException("/eternity wound <percent>");
                }
                double percent = parseDouble(args[1], 0, 100);
                EntityEternity body = director.body();
                if (body != null) {
                    body.setHealth((float) Math.max(1, body.getHealth() - body.getMaxHealth() * percent / 100D));
                } else {
                    data.health = (float) Math.max(0.01, data.health - percent / 100D);
                    data.markDirty();
                }
                reply(sender, "Eternity bleeds starlight.");
                break;
            }
            case "slay": {
                EntityEternity body = director.body();
                if (body == null) {
                    throw new CommandException("Eternity has no body nearby; use /eternity summon first.");
                }
                body.onDeath(DamageSource.causePlayerDamage(getCommandSenderAsPlayer(sender)));
                break;
            }
            case "doom": {
                float progress = args.length > 1 ? (float) parseDouble(args[1], 0, 1) : 0F;
                director.forceUnmaking(progress);
                reply(sender, "Reality begins to unmake itself.");
                break;
            }
            case "restore": {
                director.restoreReality(server);
                reply(sender, "Reality holds.");
                break;
            }
            case "recover": {
                int blocks = director.recoverWorld(server);
                reply(sender, blocks > 0 ? "Reality holds, and the world comes back: " + blocks + " blocks to put back."
                        : "Reality holds. The end of the world took nothing that needs putting back.");
                break;
            }
            case "comet":
                comet(server, sender, args);
                break;
            case "tribunal":
                tribunal(server, sender, args);
                break;
            case "inbetweener":
                inBetweener(server, sender, args);
                break;
            case "warlock":
                warlock(server, sender, args);
                break;
            case "champion":
                champion(server, sender, args);
                break;
            case "vault":
                vault(server, sender, args);
                break;
            case "grandmaster":
                grandmaster(server, sender, args);
                break;
            case "story":
                story(sender, args);
                break;
            case "synths":
                // The link glasses' ability (1.20's synth_link power ran this): its slots name which of them.
                com.matoon.eternity.entity.SynthLink.open(getCommandSenderAsPlayer(sender), args.length > 1 ? parseInt(args[1], 1, 64) - 1 : -1);
                break;
            case "synthbeam":
                // The powers of someone living in a synthezoid (ability.SynthAbilities runs the same).
                // Held: "start" as the key goes down (or nothing), "stop" as it comes up.
                if (args.length > 1 && "stop".equals(args[1])) {
                    com.matoon.eternity.entity.SynthPlayer.release(getCommandSenderAsPlayer(sender));
                } else {
                    com.matoon.eternity.entity.SynthPlayer.fire(getCommandSenderAsPlayer(sender));
                }
                break;
            case "synthprojection":
                com.matoon.eternity.entity.SynthPlayer.toggleProjection(getCommandSenderAsPlayer(sender));
                break;
            case "synthdensity":
                // Out of phase, or dense, or back to solid from either.
                com.matoon.eternity.entity.SynthDensity.toggle(getCommandSenderAsPlayer(sender), args.length > 1 && "dense".equals(args[1])
                        ? com.matoon.eternity.entity.SynthDensity.Mode.DENSE : com.matoon.eternity.entity.SynthDensity.Mode.PHASED);
                break;
            case "synthmenu":
                com.matoon.eternity.entity.SynthPlayer.openMenu(getCommandSenderAsPlayer(sender));
                break;
            case "synth":
                synth(sender, args);
                break;
            case "magusfight": {
                // The Magus's last fight, at once: /eternity magusfight [start|ambush|grab|power|snap|stop|...]
                String[] rest = args.length > 1 ? java.util.Arrays.copyOfRange(args, 1, args.length) : new String[]{"start"};
                reply(sender, com.matoon.eternity.story.StoryDirector.INSTANCE.command(getCommandSenderAsPlayer(sender), "magusfight", rest));
                break;
            }
            case "nexus": {
                EntityPlayerMP player = args.length > 1 ? getPlayer(server, sender, args[1]) : getCommandSenderAsPlayer(sender);
                NexusDirector.INSTANCE.enter(player);
                reply(sender, player.getName() + " falls into the Nexus of All Realities.");
                break;
            }
            case "reset": {
                if (data.phase == EternityData.Phase.UNMAKING || data.phase == EternityData.Phase.VOID) {
                    director.restoreReality(server);
                }
                director.vanish();
                data.phase = EternityData.Phase.ROAMING;
                data.target = null;
                data.health = 1F;
                data.nextRiftAt = -1;
                data.marks.clear();
                data.markDirty();
                reply(sender, "Eternity forgets everything.");
                break;
            }
            default:
                throw new WrongUsageException(getUsage(sender));
        }
    }


    /**
     * Dev helpers for living in a synthezoid: /eternity synth become <vision|white_vision|ultron> [solar|power|space|...]
     * (a body holding your mind is built where you stand and you wake in it), leave (your own body back), chip (a Mind
     * Chip of yours), status.
     */
    private static void synth(ICommandSender sender, String[] args) throws CommandException {
        EntityPlayerMP player = getCommandSenderAsPlayer(sender);
        String action = args.length > 1 ? args[1] : "status";
        switch (action) {
            case "become": {
                com.matoon.eternity.entity.EntitySynthezoid.Variant variant = com.matoon.eternity.entity.EntitySynthezoid.Variant.VISION;
                if (args.length > 2) {
                    try {
                        variant = com.matoon.eternity.entity.EntitySynthezoid.Variant.valueOf(args[2].toUpperCase(java.util.Locale.ROOT));
                    } catch (IllegalArgumentException e) {
                        throw new WrongUsageException("/eternity synth become <vision|white_vision|ultron> [solar|<stone>]");
                    }
                }
                net.minecraft.item.ItemStack stone = net.minecraft.item.ItemStack.EMPTY;
                if (args.length > 3) {
                    if ("solar".equals(args[3])) {
                        stone = new net.minecraft.item.ItemStack(com.matoon.eternity.item.EternityItems.SOLAR_GEM);
                    } else {
                        net.minecraft.item.Item item = net.minecraft.item.Item.REGISTRY.getObject(new net.minecraft.util.ResourceLocation(
                                args[3].contains(":") ? args[3] : "infinity:" + args[3] + "_stone"));
                        if (item == null) {
                            throw new WrongUsageException("No stone " + args[3]);
                        }
                        stone = new net.minecraft.item.ItemStack(item);
                    }
                }
                if (com.matoon.eternity.soul.Bodies.inSynth(player)) {
                    com.matoon.eternity.soul.Bodies.leave(player);
                }
                com.matoon.eternity.entity.EntitySynthezoid synth = com.matoon.eternity.entity.EntitySynthezoid.build(player.world, variant,
                        com.matoon.eternity.item.ItemMindChip.of(player), stone);
                synth.setLocationAndAngles(player.posX, player.posY, player.posZ, player.rotationYaw, 0F);
                player.world.spawnEntity(synth);
                com.matoon.eternity.soul.MindUploads.wake(player, synth);
                reply(sender, "You wake in " + variant.title + ".");
                break;
            }
            case "leave":
                com.matoon.eternity.soul.Bodies.leave(player);
                reply(sender, "You are in your own body again.");
                break;
            case "chip":
                if (!player.inventory.addItemStackToInventory(com.matoon.eternity.item.ItemMindChip.of(player))) {
                    throw new WrongUsageException("No room for a chip.");
                }
                reply(sender, "A Mind Chip of yours.");
                break;
            case "status": {
                net.minecraft.nbt.NBTTagCompound look = com.matoon.eternity.soul.Bodies.look(player);
                reply(sender, look == null ? "You live in your own body." : "You live in " + look.getString(com.matoon.eternity.entity.SynthPlayer.NAME)
                        + " (" + look.getString("Variant") + "): " + com.matoon.eternity.entity.SynthDensity.mode(player)
                        + (look.getBoolean(com.matoon.eternity.entity.SynthPlayer.PROJECTING) ? ", projecting" : ""));
                break;
            }
            default:
                throw new WrongUsageException("/eternity synth <become <body> [solar|<stone>]|leave|chip|status>");
        }
    }

    private static void comet(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        CometDirector comet = CometDirector.INSTANCE;
        CometData data = comet.data();
        String action = args.length > 1 ? args[1] : "status";
        switch (action) {
            case "status": {
                reply(sender, "Comet " + data.phase + (data.isVisible() ? " in dimension " + data.dimension
                        + String.format(" at %.0f %.0f %.0f", data.x, data.y, data.z) : ""));
                reply(sender, String.format("Integrity %.1f%%, unseen for %ds of %ds%s", comet.integrity(data) * 100F,
                        data.lostTicks / 20, EternityConfig.comet.escapeSeconds,
                        data.breaker.isEmpty() ? "" : ", last struck by " + data.breaker));
                break;
            }
            case "summon": {
                EntityPlayerMP player = getCommandSenderAsPlayer(sender);
                if (data.phase == CometData.Phase.SHATTERED) {
                    throw new CommandException("The comet was broken open; it will never return. Use /eternity comet restore first.");
                }
                if (data.phase == CometData.Phase.CRACKING) {
                    throw new CommandException("The comet is already breaking open.");
                }
                boolean space = player.dimension == EternityConfig.comet.spaceDimension || Galacticraft.isSpace(player.world);
                comet.appear(player, space);
                reply(sender, "A light tears across the sky.");
                break;
            }
            case "wound": {
                if (args.length < 3) {
                    throw new WrongUsageException("/eternity comet wound <percent>");
                }
                comet.wound(parseDouble(args[2], 0, 100) / 100D, sender.getName());
                reply(sender, String.format("The comet's integrity is %.1f%%.", comet.integrity(data) * 100F));
                break;
            }
            case "depart": {
                comet.depart();
                reply(sender, "The comet slips away.");
                break;
            }
            case "restore": {
                comet.restore();
                reply(sender, "The comet is whole again, somewhere out in the dark.");
                break;
            }
            default:
                throw new WrongUsageException("/eternity comet <status|summon|wound <percent>|depart|restore>");
        }
    }

    private static void tribunal(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        TribunalDirector tribunal = TribunalDirector.INSTANCE;
        TribunalData data = tribunal.data();
        String action = args.length > 1 ? args[1] : "status";
        switch (action) {
            case "status": {
                String target = data.target == null ? "nobody" : name(server, data.target);
                reply(sender, "The Living Tribunal is " + (tribunal.isJudging() ? "judging " + target
                        : data.summonAt >= 0 ? "coming for " + target + " in " + Math.max(0, (data.summonAt - data.clock) / 20) + "s"
                        : "watching"));
                int limit = EternityConfig.tribunal.perWorld;
                reply(sender, "Absorbed " + data.absorbed + " of " + (limit < 0 ? "unlimited" : String.valueOf(limit)) + " this world holds");
                reply(sender, "Cast out: " + (data.banished.isEmpty() ? "nobody" : String.join(", ", data.banished.values())));
                break;
            }
            case "summon": {
                EntityPlayerMP player = args.length > 2 ? getPlayer(server, sender, args[2]) : getCommandSenderAsPlayer(sender);
                if (!tribunal.summon(player)) {
                    throw new CommandException("The Living Tribunal is already sitting in judgement.");
                }
                reply(sender, "He comes for " + player.getName() + ".");
                break;
            }
            case "pardon": {
                if (args.length < 3) {
                    throw new WrongUsageException("/eternity tribunal pardon <player>");
                }
                if (!tribunal.pardon(args[2])) {
                    throw new CommandException(args[2] + " was never cast out.");
                }
                reply(sender, args[2] + " may return.");
                break;
            }
            default:
                throw new WrongUsageException("/eternity tribunal <status|summon [player]|pardon <player>>");
        }
    }

    private static void inBetweener(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        InBetweenerDirector director = InBetweenerDirector.INSTANCE;
        InBetweenerData data = director.data();
        String action = args.length > 1 ? args[1] : "status";
        switch (action) {
            case "status": {
                String visitor = director.visitorName(server);
                Vec3d drift = director.driftPoint();
                reply(sender, "The In-Betweener is " + (data.inBetweenerAbsorbed ? "inside an Astral Regulator"
                        : drift != null ? String.format("drifting empty through the Nexus near %d %d %d", (int) drift.x, (int) drift.y, (int) drift.z)
                        : data.broken ? "lying outside his broken glass" : "in his glass")
                        + (visitor != null ? ", with " + visitor : "")
                        + String.format(", at %d %d %d in dimension %d", (int) Math.floor(Nexus.JUNCTION_X), (int) Math.floor(Nexus.JUNCTION_Y),
                        (int) Math.floor(Nexus.JUNCTION_Z), Nexus.dimension()));
                reply(sender, "Soul Gem: " + (director.wearsGem() ? "on his brow"
                        : data.gemTaken ? "taken by " + data.gemHolder : "not his (one exists elsewhere, or holdsSoulStone is off)"));
                if (data.wrathAt >= 0) {
                    reply(sender, "Order and Chaos arrive in " + Math.max(0, (data.wrathAt - data.clock) / 20) + "s");
                }
                if (data.inBetweenerAbsorbed || data.orderAbsorbed || data.chaosAbsorbed) {
                    reply(sender, "Inside Astral Regulators:" + (data.inBetweenerAbsorbed ? " the In-Betweener" : "")
                            + (data.orderAbsorbed ? " Master Order" : "") + (data.chaosAbsorbed ? " Lord Chaos" : ""));
                }
                reply(sender, "He remembers " + data.memories.size() + " visitors and refuses " + data.castOut.size());
                break;
            }
            case "visit": {
                EntityPlayerMP player = args.length > 2 ? getPlayer(server, sender, args[2]) : getCommandSenderAsPlayer(sender);
                InBetweenerDirector.visit(player);
                reply(sender, player.getName() + " stands at the edge of the grey.");
                break;
            }
            case "wrath": {
                if (!data.broken) {
                    throw new CommandException("His glass is whole; Order and Chaos have no reason to come.");
                }
                director.hastenWrath();
                reply(sender, "Order and Chaos arrive.");
                break;
            }
            case "masters": {
                EntityPlayerMP player = args.length > 2 ? getPlayer(server, sender, args[2]) : getCommandSenderAsPlayer(sender);
                if (player.dimension != Nexus.dimension()) {
                    throw new CommandException("They only come to the Nexus. Use /eternity inbetweener visit first.");
                }
                director.summonMasters(player);
                reply(sender, "Master Order and Lord Chaos turn their attention to " + player.getName() + ".");
                break;
            }
            case "revive": {
                director.revive();
                reply(sender, "He is back in his glass, colour and all. He still remembers everyone.");
                break;
            }
            case "reset": {
                director.restore();
                reply(sender, "His glass is whole, he and his masters are back if they were absorbed, the gem is on his brow unless a Soul Stone exists elsewhere, and he remembers nobody.");
                break;
            }
            default:
                throw new WrongUsageException("/eternity inbetweener <status|visit [player]|wrath|masters [player]|revive|reset>");
        }
    }

    private static void warlock(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        String action = args.length > 1 ? args[1] : "status";
        EntityAdamWarlock warlock = findWarlock(server);
        switch (action) {
            case "status": {
                if (warlock == null) {
                    reply(sender, "Adam Warlock is nowhere near.");
                    break;
                }
                reply(sender, String.format("Adam Warlock is %s in dimension %d at %.0f %.0f %.0f, %.0f of %.0f health%s%s",
                        warlock.getState().name().toLowerCase(), warlock.dimension, warlock.posX, warlock.posY, warlock.posZ,
                        warlock.getHealth(), warlock.getMaxHealth(), warlock.isEvolved() ? ", evolved" : "",
                        warlock.isShowcase() ? ", showing off" : warlock.isCalm() ? ", pulling his punches" : ""));
                break;
            }
            case "summon":
            case "showcase": {
                EntityPlayerMP player = args.length > 2 ? getPlayer(server, sender, args[2]) : getCommandSenderAsPlayer(sender);
                if (warlock != null) {
                    warlock.setDead();
                }
                EntityAdamWarlock fresh = new EntityAdamWarlock(player.world);
                boolean showcase = "showcase".equals(action);
                fresh.arrive(player, showcase, showcase);
                player.world.spawnEntity(fresh);
                reply(sender, showcase ? "Adam Warlock arrives to show " + player.getName() + " what he can do. He will not hurt anyone."
                        : "Adam Warlock comes for " + player.getName() + ".");
                break;
            }
            case "fight":
            case "calm": {
                requireWarlock(warlock).setCalm("calm".equals(action));
                reply(sender, "calm".equals(action) ? "He pulls his punches." : "He stops holding back.");
                break;
            }
            case "move": {
                if (args.length < 3) {
                    throw new WrongUsageException("/eternity warlock move <taunt|flyby|combo|volley|beam|dive|cocoon>");
                }
                EntityAdamWarlock.Move move;
                try {
                    move = EntityAdamWarlock.Move.valueOf(args[2].toUpperCase());
                } catch (IllegalArgumentException e) {
                    throw new WrongUsageException("/eternity warlock move <taunt|flyby|combo|volley|beam|dive|cocoon>");
                }
                requireWarlock(warlock).order(move);
                reply(sender, "He will " + args[2].toLowerCase() + " next.");
                break;
            }
            case "wound": {
                if (args.length < 3) {
                    throw new WrongUsageException("/eternity warlock wound <percent>");
                }
                EntityAdamWarlock target = requireWarlock(warlock);
                target.setHealth((float) Math.max(2D, target.getHealth() - target.getMaxHealth() * parseDouble(args[2], 0, 100) / 100D));
                reply(sender, String.format("Adam Warlock has %.0f health left.", target.getHealth()));
                break;
            }
            case "dismiss": {
                requireWarlock(warlock).dismiss();
                reply(sender, "He leaves.");
                break;
            }
            default:
                throw new WrongUsageException("/eternity warlock <status|summon [player]|showcase [player]|fight|calm|move <move>|wound <percent>|dismiss>");
        }
    }

    private static void vault(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        String action = args.length > 1 ? args[1] : "visit";
        WorldServer world = server.getWorld(OdinsVault.dimension());
        VaultDirector director = VaultDirector.INSTANCE;
        switch (action) {
            case "visit":
            case "leave": {
                EntityPlayerMP player = args.length > 2 ? getPlayer(server, sender, args[2]) : getCommandSenderAsPlayer(sender);
                if ("visit".equals(action)) {
                    director.enter(player);
                    reply(sender, "Sent " + player.getName() + " into Odin's Vault.");
                } else {
                    director.leave(player);
                    reply(sender, "Sent " + player.getName() + " out of Odin's Vault.");
                }
                return;
            }
            case "status": {
                VaultData data = VaultData.get();
                EntityDestroyer destroyer = VaultDirector.destroyer(world);
                long back = data.destroyerBack - server.getWorld(0).getTotalWorldTime();
                reply(sender, String.format("Odin's Vault (dimension %d): %d inside, %ds of %ds before the Destroyer wakes%s", OdinsVault.dimension(),
                        world.playerEntities.size(), director.alarm() / 20, EternityConfig.vault.destroyerDelay,
                        director.isCalm() ? ", everything pulling its blows" : ""));
                reply(sender, destroyer != null ? String.format("The Destroyer: %s, %.0f/%.0f health", destroyer.getState().name().toLowerCase(),
                        destroyer.getHealth(), destroyer.getMaxHealth())
                        : back > 0 ? String.format("The Destroyer is being mended (%ds)", back / 20) : "The Destroyer stands in its niche whenever someone is inside");
                reply(sender, String.format("Einherjar standing: %d", VaultDirector.einherjar(world).size()));
                reply(sender, data.casketTaken ? "The Casket of Ancient Winters was taken by " + data.casketTakenBy
                        : "The Casket of Ancient Winters is on its pedestal");
                reply(sender, String.format("Mjolnir %s; the Tesseract %s", data.mjolnirSet ? "was set out" : "has not been set out yet",
                        data.tesseractSet ? "was set out" : Relics.isClaimed(Relics.Kind.TESSERACT) ? "never will be (one is claimed)" : "has not been set out yet"));
                return;
            }
            case "wake":
                director.wake(requireDestroyer(world));
                reply(sender, "The Destroyer wakes.");
                return;
            case "guards":
                director.postGuards(world);
                reply(sender, "Two of the Einherjar take their posts.");
                return;
            case "calm":
            case "fight":
                director.setCalm(world, "calm".equals(action));
                reply(sender, "calm".equals(action) ? "Everything in the vault pulls its blows." : "Everything in the vault fights for real.");
                return;
            case "move": {
                EntityDestroyer.Move move = args.length > 2 ? named(EntityDestroyer.Move.class, args[2]) : null;
                if (move == null) {
                    throw new WrongUsageException("/eternity vault move <punch|backhand|hammer|stomp|ray|sweep>");
                }
                EntityDestroyer destroyer = requireDestroyer(world);
                director.wake(destroyer);
                destroyer.order(move);
                reply(sender, "The Destroyer will " + move.name().toLowerCase() + " next.");
                return;
            }
            case "guard": {
                EntityEinherjar.Move move = args.length > 2 ? named(EntityEinherjar.Move.class, args[2]) : null;
                if (move == null) {
                    throw new WrongUsageException("/eternity vault guard <thrust|jab|sweep|bash|guard>");
                }
                for (EntityEinherjar guard : VaultDirector.einherjar(world)) {
                    guard.order(move);
                }
                reply(sender, "The Einherjar will " + move.name().toLowerCase() + " next.");
                return;
            }
            case "wound": {
                if (args.length < 3) {
                    throw new WrongUsageException("/eternity vault wound <percent>");
                }
                EntityDestroyer destroyer = requireDestroyer(world);
                float share = (float) parseDouble(args[2], 0D, 100D) / 100F;
                destroyer.setHealth(Math.max(1F, destroyer.getHealth() - destroyer.getMaxHealth() * share));
                if (destroyer.getHealth() <= 1F) {
                    destroyer.onDeath(DamageSource.GENERIC);
                }
                reply(sender, String.format("The Destroyer is at %.0f/%.0f.", destroyer.getHealth(), destroyer.getMaxHealth()));
                return;
            }
            case "restore":
                director.restore(world);
                reply(sender, "The Casket is back on its pedestal, the treasures are on their stands, and the Destroyer is mended.");
                return;
            case "armor": {
                EntityPlayerMP player = getCommandSenderAsPlayer(sender);
                Vec3d at = player.getPositionVector().add(Vec3d.fromPitchYaw(0F, player.rotationYaw).scale(3D));
                EntityDestroyerArmor armor = new EntityDestroyerArmor(player.world);
                armor.setLocationAndAngles(at.x, player.posY, at.z, player.rotationYaw + 180F, 0F);
                armor.rotationYawHead = armor.renderYawOffset = player.rotationYaw + 180F;
                // As claimed from the vault (broken), fit to run (the default), or with everything forged into it (forged).
                String how = args.length > 2 ? args[2] : "full";
                if ("forged".equals(how)) {
                    armor.setForged((1 << ArmorUpgrade.values().length) - 1);
                }
                boolean broken = "broken".equals(how);
                armor.setHealth(armor.getMaxHealth() * (broken ? (float) EternityConfig.vault.armorClaimedIntegrity : 1F));
                armor.setLava(broken ? EntityDestroyerArmor.BUCKET : armor.lavaCapacity());
                player.world.spawnEntity(armor);
                reply(sender, "The Destroyer Armor stands in front of you, empty, its back open.");
                return;
            }
            default:
                throw new WrongUsageException("/eternity vault <visit [player]|leave [player]|status|wake|guards|calm|fight|move <move>"
                        + "|guard <move>|wound <percent>|restore|armor [broken|full|forged]>");
        }
    }

    private static EntityDestroyer requireDestroyer(WorldServer world) throws CommandException {
        EntityDestroyer destroyer = VaultDirector.destroyer(world);
        if (destroyer == null) {
            throw new CommandException("The Destroyer is not standing: someone must be in the vault, and it must not be broken.");
        }
        return destroyer;
    }

    @Nullable
    private static <E extends Enum<E>> E named(Class<E> type, String name) {
        for (E value : type.getEnumConstants()) {
            if (value.name().equalsIgnoreCase(name)) {
                return value;
            }
        }
        return null;
    }

    @Nullable
    private static EntityAdamWarlock findWarlock(MinecraftServer server) {
        for (WorldServer world : server.worlds) {
            for (Entity entity : world.loadedEntityList) {
                if (entity instanceof EntityAdamWarlock && !entity.isDead) {
                    return (EntityAdamWarlock) entity;
                }
            }
        }
        return null;
    }

    private static EntityAdamWarlock requireWarlock(@Nullable EntityAdamWarlock warlock) throws CommandException {
        if (warlock == null) {
            throw new CommandException("Adam Warlock is not here. Use /eternity warlock summon first.");
        }
        return warlock;
    }

    /** The story: /eternity story [status|begin|leak [kind]|home|ragna|village|dress|words|open|inner|lift|fall|reopen|vision|vault|aether|flame|warlock|betray|relight|death|hush|reset]. */
    private static void story(ICommandSender sender, String[] args) throws CommandException {
        com.matoon.eternity.story.StoryDirector director = com.matoon.eternity.story.StoryDirector.INSTANCE;
        String action = args.length > 1 ? args[1] : "status";
        if ("status".equals(action)) {
            reply(sender, director.status());
            return;
        }
        EntityPlayerMP player = getCommandSenderAsPlayer(sender);
        String[] rest = args.length > 2 ? java.util.Arrays.copyOfRange(args, 2, args.length) : new String[0];
        try {
            reply(sender, director.command(player, action, rest));
        } catch (NumberFormatException e) {
            throw new CommandException("Not a number: " + e.getMessage());
        }
    }

    private static void grandmaster(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        GrandmasterDirector director = GrandmasterDirector.INSTANCE;
        String action = args.length > 1 ? args[1] : "status";
        switch (action) {
            case "status":
                for (String line : director.describe().split("\n")) {
                    reply(sender, line);
                }
                break;
            case "begin": {
                EntityPlayerMP player = args.length > 2 ? getPlayer(server, sender, args[2]) : getCommandSenderAsPlayer(sender);
                String why = director.begin(player);
                reply(sender, why != null ? why : "The Grandmaster lays his board out around " + player.getName() + ".");
                break;
            }
            case "magus": {
                // As if they had seen the Magus rise: he comes to play, and Warlock stands with them.
                EntityPlayerMP player = args.length > 2 ? getPlayer(server, sender, args[2]) : getCommandSenderAsPlayer(sender);
                String why = director.beginMagus(player);
                reply(sender, why != null ? why : "The Grandmaster lays his board out around " + player.getName() + ", and the Magus is coming to play.");
                break;
            }
            case "end":
                reply(sender, director.end());
                break;
            case "forget":
                reply(sender, director.forget());
                break;
            case "skip":
                reply(sender, director.skipToGame());
                break;
            case "cheat":
                reply(sender, director.cheatNow());
                break;
            case "seize":
                reply(sender, director.seizeNow(args.length > 2 && "lift".equals(args[2])));
                break;
            case "rules":
                reply(sender, director.rulesNow());
                break;
            case "move": {
                if (args.length == 3 && "hint".equals(args[2])) {
                    reply(sender, director.forceHint());
                    break;
                }
                if (args.length < 6) {
                    throw new WrongUsageException("/eternity grandmaster move <fromX> <fromY> <toX> <toY|hint>");
                }
                int from = Kingstable.at(parseInt(args[2], 0, 6), parseInt(args[3], 0, 6));
                int to = Kingstable.at(parseInt(args[4], 0, 6), parseInt(args[5], 0, 6));
                reply(sender, director.force(from, to));
                break;
            }
            case "strike": {
                if (args.length < 4) {
                    throw new WrongUsageException("/eternity grandmaster strike <x> <y> [times]");
                }
                EntityPlayerMP player = getCommandSenderAsPlayer(sender);
                int square = Kingstable.at(parseInt(args[2], 0, 6), parseInt(args[3], 0, 6));
                reply(sender, director.strikeFor(player, square, args.length > 4 ? parseInt(args[4], 1, 200) : 1));
                break;
            }
            case "showcase": {
                EntityPlayerMP player = args.length > 2 ? getPlayer(server, sender, args[2]) : getCommandSenderAsPlayer(sender);
                EntityGrandmaster gm = new EntityGrandmaster(player.world);
                Vec3d look = player.getLookVec();
                gm.setPosition(player.posX + look.x * 5D, player.posY, player.posZ + look.z * 5D);
                gm.rotationYaw = player.rotationYaw + 180F;
                gm.setShowcase(true);
                player.world.spawnEntity(gm);
                gm.act(EntityGrandmaster.State.ARRIVE);
                reply(sender, "The Grandmaster shows " + player.getName() + " his repertoire.");
                break;
            }
            case "act": {
                if (args.length < 3) {
                    throw new WrongUsageException("/eternity grandmaster act <state> [ticks]");
                }
                EntityGrandmaster.State state = named(EntityGrandmaster.State.class, args[2]);
                int ticks = args.length > 3 ? parseInt(args[3], -1, 10000) : -1;
                int n = 0;
                for (WorldServer world : server.worlds) {
                    for (Entity entity : world.loadedEntityList) {
                        if (entity instanceof EntityGrandmaster && !entity.isDead) {
                            ((EntityGrandmaster) entity).setShowcase(false);
                            if (ticks >= 0) {
                                ((EntityGrandmaster) entity).act(state, ticks);
                            } else {
                                ((EntityGrandmaster) entity).act(state);
                            }
                            n++;
                        }
                    }
                }
                reply(sender, n == 0 ? "There is no Grandmaster here." : "The Grandmaster: " + state.name().toLowerCase() + ".");
                break;
            }
            default:
                throw new WrongUsageException("/eternity grandmaster <status|begin [player]|magus [player]|end|forget|skip|cheat|seize [lift]|move fx fy tx ty|strike x y [n]|showcase [player]|act <state> [ticks]>");
        }
    }

    private static void champion(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        ChampionDirector director = ChampionDirector.INSTANCE;
        ChampionData data = director.data();
        String action = args.length > 1 ? args[1] : "status";
        switch (action) {
            case "status": {
                reply(sender, director.describe());
                reply(sender, String.format("Tamarata (dimension %d) is %s; the Colosseum is at %d %d %d", Tamarata.dimension(),
                        data.planetDestroyed ? "broken" : "whole", Tamarata.ARENA_X, Tamarata.ARENA_Y, Tamarata.ARENA_Z));
                reply(sender, "Power Stone: " + (director.wearsStone() ? "in his brow"
                        : data.stoneTaken ? "given to " + data.stoneHolder : "not his (one exists elsewhere, or holdsPowerStone is off)"));
                EntityChampion free = findChampion(server, sender, false);
                if (free != null && !free.isManaged()) {
                    reply(sender, String.format("A summoned Champion is %s at %.0f %.0f %.0f, rage %.0f%%%s", free.getState().name().toLowerCase(),
                            free.posX, free.posY, free.posZ, free.getRage() * 100F, free.isShowcase() ? ", showing off" : ""));
                }
                break;
            }
            case "visit": {
                EntityPlayerMP player = args.length > 2 ? getPlayer(server, sender, args[2]) : getCommandSenderAsPlayer(sender);
                ChampionDirector.visit(player);
                reply(sender, data.planetDestroyed ? player.getName() + " drifts at the edge of what is left of Tamarata."
                        : player.getName() + " stands outside the Colosseum on Tamarata.");
                break;
            }
            case "summon":
            case "showcase": {
                EntityPlayerMP player = args.length > 2 ? getPlayer(server, sender, args[2]) : getCommandSenderAsPlayer(sender);
                EntityChampion old = findChampion(server, sender, false);
                if (old != null && !old.isManaged()) {
                    old.setDead();
                }
                boolean showcase = "showcase".equals(action);
                EntityChampion fresh = new EntityChampion(player.world);
                Vec3d look = player.getLookVec();
                double x = player.posX + look.x * 7D, z = player.posZ + look.z * 7D;
                fresh.setLocationAndAngles(x, player.posY + 0.5D, z, player.rotationYaw + 180F, 0F);
                fresh.setCalm(showcase, showcase);
                fresh.setStone(true);
                player.world.spawnEntity(fresh);
                fresh.challenge(player);
                reply(sender, showcase ? "The Champion of the Universe shows " + player.getName() + " what he can do. He will not hurt anyone."
                        : "The Champion of the Universe calls out " + player.getName() + ". Nothing he does here will break any world.");
                break;
            }
            case "move": {
                if (args.length < 3) {
                    throw new WrongUsageException("/eternity champion move <flex|challenge|jab_cross|hook|uppercut|haymaker|grab|rush|pound|counter|roar|hammer|breaker>");
                }
                EntityChampion.Move move;
                try {
                    move = EntityChampion.Move.valueOf(args[2].toUpperCase());
                } catch (IllegalArgumentException e) {
                    throw new WrongUsageException("/eternity champion move <flex|challenge|jab_cross|hook|uppercut|haymaker|grab|rush|pound|counter|roar|hammer|breaker>");
                }
                requireChampion(findChampion(server, sender, true)).order(move);
                reply(sender, "He will " + args[2].toLowerCase().replace('_', ' ') + " next.");
                break;
            }
            case "rage": {
                if (args.length < 3) {
                    throw new WrongUsageException("/eternity champion rage <0-100>");
                }
                EntityChampion champion = requireChampion(findChampion(server, sender, true));
                champion.setRage((float) parseDouble(args[2], 0, 100) / 100F);
                reply(sender, String.format("His rage is %.0f%% (%s).", champion.getRage() * 100F, EntityChampion.stageName(champion.getStage())));
                break;
            }
            case "break": {
                if (!director.forceBreak(getCommandSenderAsPlayer(sender))) {
                    throw new CommandException(data.planetDestroyed ? "Tamarata is already broken. Use /eternity champion restore first."
                            : "Tamarata is not loaded. Use /eternity champion visit first.");
                }
                reply(sender, "He loses his temper completely.");
                break;
            }
            case "strand": {
                director.forceStrand();
                reply(sender, "Tamarata breaks; he is adrift in the wreck.");
                break;
            }
            case "restore": {
                director.restore();
                reply(sender, "He is back in his Colosseum with the stone in his brow. Tamarata is whole wherever it has not yet been broken; chunks generated from now on are whole again.");
                break;
            }
            case "dismiss": {
                EntityChampion champion = requireChampion(findChampion(server, sender, false));
                if (champion.isManaged()) {
                    throw new CommandException("That is the Champion of Tamarata; he goes where the story takes him. Only summoned ones can be dismissed.");
                }
                champion.setDead();
                reply(sender, "He goes.");
                break;
            }
            default:
                throw new WrongUsageException("/eternity champion <status|visit [player]|summon [player]|showcase [player]|move <move>|rage <0-100>|break|strand|restore|dismiss>");
        }
    }

    /** The Champion nearest whoever asked: a summoned one, or the one on Tamarata. */
    @Nullable
    private static EntityChampion findChampion(MinecraftServer server, ICommandSender sender, boolean preferDirector) {
        EntityChampion best = null;
        double bestDistance = Double.MAX_VALUE;
        Entity asker = sender.getCommandSenderEntity();
        for (WorldServer world : server.worlds) {
            for (Entity entity : world.loadedEntityList) {
                if (entity instanceof EntityChampion && !entity.isDead) {
                    double d = asker != null && asker.world == world ? asker.getDistanceSq(entity) : 1.0E12D;
                    if (d < bestDistance) {
                        best = (EntityChampion) entity;
                        bestDistance = d;
                    }
                }
            }
        }
        EntityChampion body = ChampionDirector.INSTANCE.body();
        return best == null || preferDirector && body != null && !body.isDead && bestDistance > 64D * 64D ? body : best;
    }

    private static EntityChampion requireChampion(@Nullable EntityChampion champion) throws CommandException {
        if (champion == null) {
            throw new CommandException("The Champion is not here. Use /eternity champion visit, or /eternity champion summon.");
        }
        return champion;
    }

    /** Who claimed each relic and when, where it is now, and a way to forget a claim. */
    private void relics(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        RelicLedger ledger = RelicLedger.get();
        if (args.length > 1 && "release".equals(args[1])) {
            Relics.Kind kind = args.length > 2 ? Relics.Kind.byName(args[2]) : null;
            if (kind == null) {
                throw new WrongUsageException("/eternity relics release <tesseract|soul_stone|power_stone|mind_stone|reality_stone|time_stone>");
            }
            Relics.release(kind);
            reply(sender, "Nobody holds " + kind.title + " any more. The next copy someone takes becomes the true one.");
            return;
        }
        long now = server.getWorld(0).getTotalWorldTime();
        for (Relics.Kind kind : Relics.Kind.values()) {
            RelicLedger.Claim claim = ledger.claim(kind);
            reply(sender, claim == null ? kind.title + ": unclaimed"
                    : kind.title + ": claimed by " + claim.claimantName + ", " + (now - claim.at) / 24000L + " days ago"
                    + (claim.opened ? " (broken open: it is the Space Stone now)" : ""));
        }
        for (Map.Entry<String, RelicLedger.Sighting> entry : ledger.lastSeen.entrySet()) {
            RelicLedger.Sighting s = entry.getValue();
            reply(sender, String.format(" - %s: %s in dimension %d at %.0f %.0f %.0f", entry.getKey(),
                    s.holder.isEmpty() ? "last seen" : "carried by " + s.holder, s.dimension, s.x, s.y, s.z));
        }
    }

    private static void ensureAlive(EternityData data) throws CommandException {
        if (data.phase != EternityData.Phase.ROAMING && data.phase != EternityData.Phase.HUNTING) {
            throw new CommandException("Eternity is gone (" + data.phase + "). Use /eternity restore, then /eternity reset, to bring him back.");
        }
    }

    private static Director.Destination destinationNear(EntityPlayerMP player) {
        double yaw = Math.toRadians(player.rotationYaw);
        return new Director.Destination(player.dimension, player.posX - Math.sin(yaw) * 40D, player.posY - 2D, player.posZ + Math.cos(yaw) * 40D);
    }

    private static String name(MinecraftServer server, UUID id) {
        EntityPlayerMP player = server.getPlayerList().getPlayerByUUID(id);
        return player != null ? player.getName() : id.toString().substring(0, 8);
    }

    private static void reply(ICommandSender sender, String text) {
        TextComponentString message = new TextComponentString(text);
        message.getStyle().setColor(TextFormatting.DARK_PURPLE);
        sender.sendMessage(message);
    }

    @Override
    public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args, @Nullable BlockPos targetPos) {
        if (args.length == 1) {
            return getListOfStringsMatchingLastWord(args, sender.canUseCommand(getRequiredPermissionLevel(), getName()) ? SUBCOMMANDS : new String[]{"guide"});
        }
        if (args.length == 2 && "guide".equals(args[0])) {
            return getListOfStringsMatchingLastWord(args, "save", "home", "start", "eternity", "stones", "story", "commands", "config", "faq");
        }
        if (!sender.canUseCommand(getRequiredPermissionLevel(), getName())) {
            return Collections.emptyList();
        }
        if (args.length == 2 && "config".equals(args[0])) {
            return getListOfStringsMatchingLastWord(args, "reload");
        }
        if (args.length == 2 && "tribunal".equals(args[0])) {
            return getListOfStringsMatchingLastWord(args, "status", "summon", "pardon");
        }
        if (args.length == 3 && "tribunal".equals(args[0]) && "summon".equals(args[1])) {
            return getListOfStringsMatchingLastWord(args, server.getOnlinePlayerNames());
        }
        if (args.length == 2 && "inbetweener".equals(args[0])) {
            return getListOfStringsMatchingLastWord(args, "status", "visit", "wrath", "masters", "revive", "reset");
        }
        if (args.length == 3 && "inbetweener".equals(args[0]) && "visit".equals(args[1])) {
            return getListOfStringsMatchingLastWord(args, server.getOnlinePlayerNames());
        }
        if (args.length == 2 && "synth".equals(args[0])) {
            return getListOfStringsMatchingLastWord(args, "become", "leave", "chip", "status");
        }
        if (args.length == 3 && "synth".equals(args[0]) && "become".equals(args[1])) {
            return getListOfStringsMatchingLastWord(args, "vision", "white_vision", "ultron");
        }
        if (args.length == 4 && "synth".equals(args[0]) && "become".equals(args[1])) {
            return getListOfStringsMatchingLastWord(args, "solar", "power", "space", "time", "reality", "soul", "mind");
        }
        if (args.length == 2 && "synthdensity".equals(args[0])) {
            return getListOfStringsMatchingLastWord(args, "phase", "dense");
        }
        if (args.length == 2 && "synthbeam".equals(args[0])) {
            return getListOfStringsMatchingLastWord(args, "start", "stop");
        }
        if (args.length == 2 && "warlock".equals(args[0])) {
            return getListOfStringsMatchingLastWord(args, "status", "summon", "showcase", "fight", "calm", "move", "wound", "dismiss");
        }
        if (args.length == 3 && "warlock".equals(args[0]) && "move".equals(args[1])) {
            return getListOfStringsMatchingLastWord(args, "taunt", "flyby", "combo", "volley", "beam", "dive", "cocoon");
        }
        if (args.length == 3 && "warlock".equals(args[0]) && ("summon".equals(args[1]) || "showcase".equals(args[1]))) {
            return getListOfStringsMatchingLastWord(args, server.getOnlinePlayerNames());
        }
        if (args.length == 2 && "champion".equals(args[0])) {
            return getListOfStringsMatchingLastWord(args, "status", "visit", "summon", "showcase", "move", "rage", "break", "strand", "restore", "dismiss");
        }
        if (args.length == 3 && "champion".equals(args[0]) && "move".equals(args[1])) {
            return getListOfStringsMatchingLastWord(args, "flex", "challenge", "jab_cross", "hook", "uppercut", "haymaker", "grab", "rush",
                    "pound", "counter", "roar", "hammer", "breaker");
        }
        if (args.length == 3 && "champion".equals(args[0]) && ("visit".equals(args[1]) || "summon".equals(args[1]) || "showcase".equals(args[1]))) {
            return getListOfStringsMatchingLastWord(args, server.getOnlinePlayerNames());
        }
        if (args.length >= 2 && "story".equals(args[0])) {
            return storyCompletions(args);
        }
        if (args.length == 2 && "magusfight".equals(args[0])) {
            return getListOfStringsMatchingLastWord(args, MAGUS_FIGHT);
        }
        if (args.length == 3 && "magusfight".equals(args[0]) && "look".equals(args[1])) {
            return getListOfStringsMatchingLastWord(args, MAGUS_LOOKS);
        }
        if (args.length == 2 && "omen".equals(args[0])) {
            return getListOfStringsMatchingLastWord(args, "1", "2", "3", "4", "5", "6");
        }
        if (args.length == 3 && "omen".equals(args[0])) {
            return getListOfStringsMatchingLastWord(args, server.getOnlinePlayerNames());
        }
        if (args.length == 2 && "travel".equals(args[0])) {
            return getListOfStringsMatchingLastWord(args, java.util.Arrays.stream(net.minecraftforge.common.DimensionManager.getStaticDimensionIDs())
                    .map(String::valueOf).toArray(String[]::new));
        }
        if (args.length == 3 && "grandmaster".equals(args[0]) && "move".equals(args[1])) {
            return getListOfStringsMatchingLastWord(args, "hint");
        }
        if (args.length == 2 && "grandmaster".equals(args[0])) {
            return getListOfStringsMatchingLastWord(args, "status", "begin", "magus", "end", "forget", "skip", "rules", "cheat", "seize", "move", "strike", "showcase", "act");
        }
        if (args.length == 3 && "grandmaster".equals(args[0]) && "act".equals(args[1])) {
            return getListOfStringsMatchingLastWord(args, java.util.Arrays.stream(EntityGrandmaster.State.values()).map(s -> s.name().toLowerCase()).toArray(String[]::new));
        }
        if (args.length == 3 && "grandmaster".equals(args[0]) && ("begin".equals(args[1]) || "magus".equals(args[1]) || "showcase".equals(args[1]))) {
            return getListOfStringsMatchingLastWord(args, server.getOnlinePlayerNames());
        }
        if (args.length == 2 && "vault".equals(args[0])) {
            return getListOfStringsMatchingLastWord(args, "visit", "leave", "status", "wake", "guards", "calm", "fight", "move", "guard", "wound", "restore", "armor");
        }
        if (args.length == 3 && "vault".equals(args[0]) && "armor".equals(args[1])) {
            return getListOfStringsMatchingLastWord(args, "broken", "full", "forged");
        }
        if (args.length == 3 && "vault".equals(args[0]) && "move".equals(args[1])) {
            return getListOfStringsMatchingLastWord(args, "punch", "backhand", "hammer", "stomp", "ray", "sweep");
        }
        if (args.length == 3 && "vault".equals(args[0]) && "guard".equals(args[1])) {
            return getListOfStringsMatchingLastWord(args, "thrust", "jab", "sweep", "bash", "guard");
        }
        if (args.length == 3 && "vault".equals(args[0]) && ("visit".equals(args[1]) || "leave".equals(args[1]))) {
            return getListOfStringsMatchingLastWord(args, server.getOnlinePlayerNames());
        }
        if (args.length == 2 && "relics".equals(args[0])) {
            return getListOfStringsMatchingLastWord(args, "release");
        }
        if (args.length == 3 && "relics".equals(args[0])) {
            return getListOfStringsMatchingLastWord(args, lower(Relics.Kind.values()));
        }
        if (args.length == 2 && "comet".equals(args[0])) {
            return getListOfStringsMatchingLastWord(args, "status", "summon", "wound", "depart", "restore");
        }
        if (args.length == 2 && ("hunt".equals(args[0]) || "stones".equals(args[0]) || "nexus".equals(args[0]))) {
            return getListOfStringsMatchingLastWord(args, server.getOnlinePlayerNames());
        }
        return Collections.emptyList();
    }

    /**
     * Everything /eternity story takes, gathered from the handlers it passes on to: StoryDirector's own,
     * then Oath, VaultStory, Presence, the arena, Glass, Garden and Sovereign. Kept here, so one added
     * there needs adding here too.
     */
    private static final String[] STORY = {"status", "magusfight", "reset", "journal", "hush", "answer", "phantoms", "pose", "forms", "tear", "visit", "devotion", "companion", "stance",
            // Ch.1, the Oath
            "begin", "leak", "home", "ragna", "village", "goto", "dress", "words", "open", "inner", "lift", "fall", "reopen", "vision",
            // Ch.2, the Vault
            "vault", "aether", "flame", "warlock", "betray", "relight",
            // Death, between chapters
            "death",
            // Ch.3, the Champion, and the Sovereign
            "champion", "arena", "debt", "sovereign",
            // Ch.4, the Nexus
            "rift", "glass",
            // Ch.5, the Garden
            "garden", "near", "outside", "roots", "price", "bloom",
            // The finale
            "reckoning", "aftermath"};

    /** The Magus's last fight, for testing: /eternity magusfight <...> or /eternity story magusfight <...>. */
    private static final String[] MAGUS_FIGHT = {"start", "give", "ambush", "grab", "land", "power", "look", "reach", "snap", "stop", "status"};
    private static final String[] MAGUS_LOOKS = {"worn", "cradle", "slot", "power", "snap"};

    private static List<String> storyCompletions(String[] args) {
        if (args.length == 2) {
            return getListOfStringsMatchingLastWord(args, STORY);
        }
        String action = args[1];
        if (args.length == 3) {
            switch (action) {
                case "pose":
                    return getListOfStringsMatchingLastWord(args, "stranger", "death", "ragna", "hrafn", "draugr", "gardener", "ayesha", "magus", "spawn", "temptress", "unveiled");
                case "companion":
                    return getListOfStringsMatchingLastWord(args, "ticket", "call", "dismiss");
                case "stance":
                    return getListOfStringsMatchingLastWord(args, lower(com.matoon.eternity.story.StoryData.Stance.values()));
                case "answer":
                    return getListOfStringsMatchingLastWord(args, "1", "2", "3", "4");
                case "phantoms":
                    return getListOfStringsMatchingLastWord(args, "0", "1", "2", "3");
                case "devotion":
                    return getListOfStringsMatchingLastWord(args, "0", "2", "4", "6", "8", "10", "13", "16", "20", "25");
                case "visit":
                    return getListOfStringsMatchingLastWord(args, "fury");
                case "leak":
                    return getListOfStringsMatchingLastWord(args, "0", "1", "2", "3", "4", "5");
                case "goto":
                    return getListOfStringsMatchingLastWord(args, "mound", "ragna", "step", "graves", "hall", "door", "ward");
                case "death":
                    return getListOfStringsMatchingLastWord(args, "champion", "glass", "regulator", "garden", "waiting");
                case "glass":
                    return getListOfStringsMatchingLastWord(args, "betrayed");
                case "garden":
                    return getListOfStringsMatchingLastWord(args, "here", "reset", "near", "outside", "hedge", "bound", "spared");
                case "sovereign":
                    return getListOfStringsMatchingLastWord(args, "status", "visit", "stage", "open", "duel", "ascent", "look", "seen", "poses", "yaws");
                case "magusfight":
                    return getListOfStringsMatchingLastWord(args, MAGUS_FIGHT);
                default:
                    return Collections.emptyList();
            }
        }
        if (args.length == 4 && "pose".equals(action)) {
            return getListOfStringsMatchingLastWord(args, lower(com.matoon.eternity.entity.NorsePose.values()));
        }
        if (args.length == 5 && "pose".equals(action)) {
            return getListOfStringsMatchingLastWord(args, "walk", "shine", "both", "armed");
        }
        if (args.length == 4 && "phantoms".equals(action)) {
            return getListOfStringsMatchingLastWord(args, "1", "2", "3", "4");
        }
        if (args.length == 4 && "sovereign".equals(action) && "open".equals(args[2])) {
            return getListOfStringsMatchingLastWord(args, "atrium", "cocoons", "vats", "archive", "gallery", "sanctum");
        }
        if (args.length == 4 && "magusfight".equals(action) && "look".equals(args[2])) {
            return getListOfStringsMatchingLastWord(args, MAGUS_LOOKS);
        }
        if (args.length == 4 && "sovereign".equals(action) && "duel".equals(args[2])) {
            return getListOfStringsMatchingLastWord(args, "death");
        }
        return Collections.emptyList();
    }

    private static String[] lower(Enum<?>[] values) {
        return java.util.Arrays.stream(values).map(v -> v.name().toLowerCase()).toArray(String[]::new);
    }
}
