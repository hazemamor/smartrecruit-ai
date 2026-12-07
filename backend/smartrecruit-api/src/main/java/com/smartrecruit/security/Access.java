package com.smartrecruit.security;

import com.smartrecruit.entity.User;
import com.smartrecruit.enums.Role;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Règles d'accès côté serveur partagées par les services. */
public final class Access {
    private Access() { }

    public static boolean isAdmin(User u) { return u.getRole() == Role.ADMIN; }

    public static void requireOwnerOrAdmin(Long ownerId, User me) {
        if (!isAdmin(me) && !me.getId().equals(ownerId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Cette ressource ne relève pas de votre périmètre.");
        }
    }
}
