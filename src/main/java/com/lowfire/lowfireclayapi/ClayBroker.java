package com.lowfire.clayapi;

import com.lowfire.clayapi.model.ClayMail;
import com.lowfire.clayapi.model.ClayPackage;
import com.lowfire.clayapi.model.ClayPermission;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Function;

public class ClayBroker {

    private final LowFireClayAPI plugin;
    private final Map<String, Function<ClayMail, String>> mailHandlers = new ConcurrentHashMap<>();
    private final Map<String, Consumer<ClayPackage>> packageHandlers = new ConcurrentHashMap<>();
    private final Map<String, String> sharedDatabase = new ConcurrentHashMap<>();
    private final Map<String, Set<ClayPermission>> acl = new ConcurrentHashMap<>();
    private final List<String> deadLetter = Collections.synchronizedList(new ArrayList<>());
    private boolean auditMode = false;

    public ClayBroker(LowFireClayAPI plugin) {
        this.plugin = plugin;
    }

    public void loadAcl(Map<String, Set<ClayPermission>> newAcl) {
        acl.clear();
        acl.putAll(newAcl);
    }

    public void setAuditMode(boolean enabled) {
        this.auditMode = enabled;
    }

    public boolean isAuditMode() {
        return auditMode;
    }

    public void registerMailHandler(String recipientPlugin, Function<ClayMail, String> handler) {
        mailHandlers.put(recipientPlugin, handler);
    }

    public void registerPackageHandler(String recipientPlugin, Consumer<ClayPackage> handler) {
        packageHandlers.put(recipientPlugin, handler);
    }

    public boolean hasPermission(String sender, String recipient, ClayPermission perm) {
        Set<ClayPermission> perms = acl.get(sender + "->" + recipient);
        return perms != null && perms.contains(perm);
    }

    /**
     * Envía un ClayMail (con validación ACL, confirmación y dead-letter si falla).
     */
    public String sendMail(ClayMail mail) {
        if (auditMode) {
            plugin.getLogger().info("[AUDIT MAIL] " + mail.txId() + " " + mail.sender()
                    + " -> " + mail.recipient() + " (" + mail.action() + ")");
        }

        if (!hasPermission(mail.sender(), mail.recipient(), mail.requiredPermission())) {
            recordDeadLetter(mail.txId(), "ACL_DENIED: " + mail.sender() + "->" + mail.recipient());
            return "DENIED_ACL";
        }

        Function<ClayMail, String> handler = mailHandlers.get(mail.recipient());
        if (handler == null) {
            recordDeadLetter(mail.txId(), "RECIPIENT_OFFLINE: " + mail.recipient());
            return "OFFLINE";
        }

        try {
            return handler.apply(mail);
        } catch (Exception ex) {
            recordDeadLetter(mail.txId(), "ERROR: " + ex.getMessage());
            return "ERROR";
        }
    }

    /**
     * Envía un ClayPackage rápido (sin ACK ni dead-letter).
     */
    public void sendPackage(ClayPackage pkg) {
        if (auditMode) {
            plugin.getLogger().info("[AUDIT PKG] " + pkg.sender()
                    + " -> " + pkg.recipient() + " [" + pkg.topic() + "]");
        }
        Consumer<ClayPackage> handler = packageHandlers.get(pkg.recipient());
        if (handler != null) {
            try {
                handler.accept(pkg);
            } catch (Exception ignored) {
                // Fire and forget: no bloquea ni devuelve error al emisor
            }
        }
    }

    // --- Modo DataBase compartido ---
    public void dbSet(String key, String value) {
        sharedDatabase.put(key, value);
    }

    public String dbGet(String key) {
        return sharedDatabase.get(key);
    }

    public Set<String> getRegisteredReceivers() {
        Set<String> all = new HashSet<>(mailHandlers.keySet());
        all.addAll(packageHandlers.keySet());
        return all;
    }

    public List<String> getDeadLetter() {
        return new ArrayList<>(deadLetter);
    }

    private void recordDeadLetter(String txId, String reason) {
        deadLetter.add(txId + " | " + reason);
        plugin.getLogger().warning("[DeadLetter] " + txId + " -> " + reason);
    }
}