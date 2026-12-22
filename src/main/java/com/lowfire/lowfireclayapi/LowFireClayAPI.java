package com.lowfire.clayapi;

import com.lowfire.clayapi.model.ClayMail;
import com.lowfire.clayapi.model.ClayPackage;
import com.lowfire.clayapi.model.ClayPermission;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.*;

public final class LowFireClayAPI extends JavaPlugin {

    private static LowFireClayAPI instance;
    private ClayBroker broker;
    private File senderFolder;
    private File receiverFolder;

    public static LowFireClayAPI get() {
        return instance;
    }

    public ClayBroker getBroker() {
        return broker;
    }

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        saveResource("acl.yml", false);

        this.broker = new ClayBroker(this);
        this.senderFolder = new File(getDataFolder(), "ClaySender");
        this.receiverFolder = new File(getDataFolder(), "ClayReceiver");

        createFoldersAndExamples();
        reloadAll();

        getLogger().info("LowFire ClayAPI habilitada. Carpetas ClaySender y ClayReceiver listas.");
    }

    private void createFoldersAndExamples() {
        if (!senderFolder.exists()) senderFolder.mkdirs();
        if (!receiverFolder.exists()) receiverFolder.mkdirs();

        File exSender = new File(senderFolder, "_example_sender.yml");
        if (!exSender.exists()) {
            YamlConfiguration yml = new YamlConfiguration();
            yml.set("id", "buy_departamento");
            yml.set("type", "MAIL");
            yml.set("sender", "LFEconomyPlus");
            yml.set("recipient", "LFLuckyCoin");
            yml.set("action", "RESERVE_AND_CHARGE");
            yml.set("timeout_ms", 2000);
            try { yml.save(exSender); } catch (IOException ignored) {}
        }

        File exReceiver = new File(receiverFolder, "_example_receiver.yml");
        if (!exReceiver.exists()) {
            YamlConfiguration yml = new YamlConfiguration();
            yml.set("id", "handle_charge");
            yml.set("listen_to", "RESERVE_AND_CHARGE");
            yml.set("allowed_senders", List.of("LFEconomyPlus"));
            yml.set("permission_required", "ACTION");
            yml.set("execute_command", "lc internal_charge {player} {amount} {txId}");
            try { yml.save(exReceiver); } catch (IOException ignored) {}
        }
    }

    public void reloadAll() {
        reloadConfig();
        File aclFile = new File(getDataFolder(), "acl.yml");
        YamlConfiguration aclYml = YamlConfiguration.loadConfiguration(aclFile);
        Map<String, Set<ClayPermission>> parsedAcl = new HashMap<>();

        ConfigurationSection rules = aclYml.getConfigurationSection("rules");
        if (rules != null) {
            for (String route : rules.getKeys(false)) {
                Set<ClayPermission> perms = EnumSet.noneOf(ClayPermission.class);
                for (String p : rules.getStringList(route)) {
                    try { perms.add(ClayPermission.valueOf(p.toUpperCase())); } catch (Exception ignored) {}
                }
                parsedAcl.put(route, perms);
            }
        }
        broker.loadAcl(parsedAcl);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("lowfire.clay.admin")) {
            sender.sendMessage("§cNo tenés permiso para usar LowFire ClayAPI.");
            return true;
        }
        if (args.length == 0 || args[0].equalsIgnoreCase("status")) {
            int senders = senderFolder.listFiles() != null ? senderFolder.listFiles().length : 0;
            int receivers = receiverFolder.listFiles() != null ? receiverFolder.listFiles().length : 0;
            sender.sendMessage("§6[LowFire ClayAPI] §fReceptores activos: §e" + broker.getRegisteredReceivers());
            sender.sendMessage("§6[LowFire ClayAPI] §fArchivos en ClaySender: §e" + senders + " §f| ClayReceiver: §e" + receivers);
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "reload" -> {
                reloadAll();
                sender.sendMessage("§a[ClayAPI] Configuración, ACL y carpetas recargadas.");
            }
            case "audit" -> {
                boolean enable = args.length > 1 && args[1].equalsIgnoreCase("on");
                broker.setAuditMode(enable);
                sender.sendMessage("§e[ClayAPI] Modo Audit: " + (enable ? "§aON" : "§cOFF"));
            }
            case "deadletter" -> {
                List<String> list = broker.getDeadLetter();
                sender.sendMessage("§c[ClayAPI] DeadLetter (" + list.size() + "):");
                list.forEach(entry -> sender.sendMessage(" §7- " + entry));
            }
            case "db" -> {
                if (args.length >= 3 && args[1].equalsIgnoreCase("get")) {
                    sender.sendMessage("§b[ClayDB] §f" + args[2] + " = §e" + broker.dbGet(args[2]));
                } else if (args.length >= 4 && args[1].equalsIgnoreCase("set")) {
                    broker.dbSet(args[2], args[3]);
                    sender.sendMessage("§a[ClayDB] Guardado: " + args[2] + " = " + args[3]);
                } else {
                    sender.sendMessage("§7Uso: /clay db <get|set> <key> [value]");
                }
            }
            case "mail" -> {
                if (args.length >= 5 && args[1].equalsIgnoreCase("test")) {
                    ClayMail mail = ClayMail.create(args[2], args[3], args[4], ClayPermission.ACTION, 2000, Map.of());
                    String res = broker.sendMail(mail);
                    sender.sendMessage("§e[ClayMail Test] §f" + mail.txId() + " -> Respuesta: §a" + res);
                } else {
                    sender.sendMessage("§7Uso: /clay mail test <sender> <recipient> <action>");
                }
            }
            case "pkg" -> {
                if (args.length >= 6 && args[1].equalsIgnoreCase("test")) {
                    ClayPackage pkg = new ClayPackage(args[2], args[3], args[4], Map.of("value", args[5]));
                    broker.sendPackage(pkg);
                    sender.sendMessage("§b[ClayPackage Test] §fPaquete disparado (sin ACK).");
                } else {
                    sender.sendMessage("§7Uso: /clay pkg test <sender> <recipient> <topic> <valor>");
                }
            }
            default -> sender.sendMessage("§7Subcomandos: status, reload, audit, deadletter, db, mail, pkg");
        }
        return true;
    }
}