package com.futureold.advancement;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.PlayerSelector;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ChatComponentTranslation;

/** The /advancement command: grants or revokes advancements, one, a criterion, or a part of the tree. */
public final class AdvancementCommand extends CommandBase {

    private static final List<String> MODES = Arrays.asList("everything", "only", "from", "through", "until");

    @Override
    public String getCommandName() {
        return "advancement";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/advancement (grant|revoke) <targets> (everything|only <advancement> [<criterion>]|from|through|until <advancement>)";
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        if (args.length < 3 || !(args[0].equals("grant") || args[0].equals("revoke")) || !MODES.contains(args[2])) {
            throw new WrongUsageException(getCommandUsage(sender));
        }
        boolean grant = args[0].equals("grant");
        List<EntityPlayerMP> players = targets(sender, args[1]);
        String mode = args[2];
        if (mode.equals("everything")) {
            perform(sender, players, grant, new ArrayList<>(Advancements.all()));
            return;
        }
        if (args.length < 4) {
            throw new WrongUsageException(getCommandUsage(sender));
        }
        Advancement a = Advancements.get(args[3]);
        if (a == null) {
            throw new CommandException("advancement.advancementNotFound", args[3]);
        }
        if (mode.equals("only") && args.length >= 5) {
            performCriterion(sender, players, grant, a, args[4]);
            return;
        }
        perform(sender, players, grant, select(a, mode));
    }

    /** AdvancementCommands.Mode: which advancements a mode takes about one. */
    private static List<Advancement> select(Advancement a, String mode) {
        Set<Advancement> out = new LinkedHashSet<>();
        if (mode.equals("until") || mode.equals("through")) {
            List<Advancement> parents = new ArrayList<>();
            for (Advancement p = a.parent; p != null; p = p.parent) {
                parents.add(p);
            }
            Collections.reverse(parents);
            out.addAll(parents);
        }
        out.add(a);
        if (mode.equals("from") || mode.equals("through")) {
            addChildren(a, out);
        }
        return new ArrayList<>(out);
    }

    private static void addChildren(Advancement a, Set<Advancement> out) {
        for (Advancement c : a.children) {
            out.add(c);
            addChildren(c, out);
        }
    }

    private static List<EntityPlayerMP> targets(ICommandSender sender, String arg) {
        EntityPlayerMP[] matched = PlayerSelector.matchPlayers(sender, arg);
        if (matched != null && matched.length > 0) {
            return Arrays.asList(matched);
        }
        return Collections.singletonList(getPlayer(sender, arg));
    }

    /** perform: every criterion of each advancement granted (or revoked); how many changed. */
    private static void perform(ICommandSender sender, List<EntityPlayerMP> players, boolean grant,
        List<Advancement> advancements) {
        int count = 0;
        for (EntityPlayerMP p : players) {
            PlayerAdvancements adv = PlayerAdvancements.of(p);
            for (Advancement a : advancements) {
                Progress progress = adv.getOrStartProgress(a);
                boolean changed = false;
                if (grant) {
                    if (!progress.isDone()) {
                        for (String c : progress.remainingCriteria()) {
                            changed |= adv.award(a, c);
                        }
                    }
                } else if (progress.hasProgress()) {
                    for (String c : progress.completedCriteria()) {
                        changed |= adv.revoke(a, c);
                    }
                }
                if (changed) {
                    count++;
                }
            }
        }
        String action = grant ? "grant" : "revoke";
        String what = advancements.size() == 1 ? "one" : "many";
        String to = players.size() == 1 ? "one" : "many";
        Object subject = advancements.size() == 1 ? advancements.get(0)
            .chatName() : advancements.size();
        Object target = players.size() == 1 ? players.get(0)
            .func_145748_c_() : players.size();
        String key = "commands.advancement." + action + "." + what + ".to." + to;
        if (count == 0) {
            throw new CommandException(key + ".failure", subject, target);
        }
        sender.addChatMessage(new ChatComponentTranslation(key + ".success", subject, target));
    }

    private static void performCriterion(ICommandSender sender, List<EntityPlayerMP> players, boolean grant,
        Advancement a, String criterion) {
        if (!a.criteria.containsKey(criterion)) {
            throw new CommandException("commands.advancement.criterionNotFound", a.chatName(), criterion);
        }
        int count = 0;
        for (EntityPlayerMP p : players) {
            PlayerAdvancements adv = PlayerAdvancements.of(p);
            if (grant ? adv.award(a, criterion) : adv.revoke(a, criterion)) {
                count++;
            }
        }
        String to = players.size() == 1 ? "one" : "many";
        Object target = players.size() == 1 ? players.get(0)
            .func_145748_c_() : players.size();
        String key = "commands.advancement." + (grant ? "grant" : "revoke") + ".criterion.to." + to;
        if (count == 0) {
            throw new CommandException(key + ".failure", criterion, a.chatName(), target);
        }
        sender.addChatMessage(new ChatComponentTranslation(key + ".success", criterion, a.chatName(), target));
    }

    @Override
    @SuppressWarnings("rawtypes")
    public List addTabCompletionOptions(ICommandSender sender, String[] args) {
        switch (args.length) {
            case 1:
                return getListOfStringsMatchingLastWord(args, "grant", "revoke");
            case 2:
                return getListOfStringsMatchingLastWord(
                    args,
                    net.minecraft.server.MinecraftServer.getServer()
                        .getAllUsernames());
            case 3:
                return getListOfStringsMatchingLastWord(args, MODES.toArray(new String[0]));
            case 4: {
                List<String> ids = new ArrayList<>();
                for (Advancement a : Advancements.all()) {
                    ids.add(a.id);
                }
                return getListOfStringsFromIterableMatchingLastWord(args, ids);
            }
            case 5: {
                Advancement a = args[2].equals("only") ? Advancements.get(args[3]) : null;
                return a == null ? null : getListOfStringsFromIterableMatchingLastWord(args, a.criteria.keySet());
            }
            default:
                return null;
        }
    }

    @Override
    public boolean isUsernameIndex(String[] args, int index) {
        return index == 1;
    }
}
