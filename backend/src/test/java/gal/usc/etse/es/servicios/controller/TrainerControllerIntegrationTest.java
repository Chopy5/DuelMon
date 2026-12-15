package gal.usc.etse.es.servicios.controller;

import gal.usc.etse.es.servicios.ApiTestBase;
import gal.usc.etse.es.servicios.model.dto.AvatarResponse;
import gal.usc.etse.es.servicios.model.entity.Avatar;
import gal.usc.etse.es.servicios.model.entity.Trainer;
import com.jayway.jsonpath.JsonPath;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Todos los casos de /api/v1/trainers: perfil propio, perfil público, búsqueda, PATCH /me y DELETE /me.
// Cada test crea sus propios entrenadores reales en la BD (ver ApiTestBase) y los da de baja al terminar.
class TrainerControllerIntegrationTest extends ApiTestBase {

    private static final String TRAINERS = API + "/trainers";
    private static final String ME = API + "/me";

    // ======================================================================
    //  GET /trainers/me
    // ======================================================================

    @Test
    void me_returnsFullPrivateProfile_withTwoStatsAtInitialElo() throws Exception {
        Trainer t = newTrainer();

        mockMvc.perform(get(ME).with(as(t)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(t.getId().toString()))
                .andExpect(jsonPath("$.username").value(t.getUsername()))
                .andExpect(jsonPath("$.mail").value(t.getMail()))
                .andExpect(jsonPath("$.coins").value(0))
                .andExpect(jsonPath("$.registeredAt").exists())
                .andExpect(jsonPath("$.avatar.id").value(Avatar.DEFAULT_ID))
                .andExpect(jsonPath("$.avatar.url").value(Matchers.endsWith("/" + Avatar.DEFAULT_ID + ".png")))
                // Una estadística por modo, siempre en el mismo orden (el del enum)
                .andExpect(jsonPath("$.stats.length()").value(2))
                .andExpect(jsonPath("$.stats[0].mode").value("random"))
                .andExpect(jsonPath("$.stats[1].mode").value("user-teams"))
                .andExpect(jsonPath("$.stats[0].elo").value(1200))
                .andExpect(jsonPath("$.stats[1].elo").value(1200))
                .andExpect(jsonPath("$.stats[0].wins").value(0))
                .andExpect(jsonPath("$.stats[0].losses").value(0))
                // Nunca se filtran datos sensibles
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void me_withoutToken_returns401() throws Exception {
        mockMvc.perform(get(ME))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void me_withTokenOfAccountThatDoesNotExist_returns404() throws Exception {
        mockMvc.perform(get(ME).with(asId(UUID.randomUUID())))
                .andExpect(status().isNotFound());
    }

    // ======================================================================
    //  GET /trainers/{id}  (perfil público)
    // ======================================================================

    @Test
    void getById_returnsOnlyPublicData() throws Exception {
        Trainer owner = newTrainer();
        Trainer other = newTrainer();

        mockMvc.perform(get(TRAINERS + "/{id}", owner.getId()).with(as(other)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(owner.getId().toString()))
                .andExpect(jsonPath("$.username").value(owner.getUsername()))
                .andExpect(jsonPath("$.registeredAt").exists())
                .andExpect(jsonPath("$.stats.length()").value(2))
                .andExpect(jsonPath("$.avatar.id").value(Avatar.DEFAULT_ID))
                // Lo privado no sale
                .andExpect(jsonPath("$.mail").doesNotExist())
                .andExpect(jsonPath("$.coins").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void getById_ownProfileAlsoWorks() throws Exception {
        Trainer t = newTrainer();

        mockMvc.perform(get(TRAINERS + "/{id}", t.getId()).with(as(t)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(t.getId().toString()));
    }

    @Test
    void getById_unknownId_returns404() throws Exception {
        Trainer viewer = newTrainer();

        mockMvc.perform(get(TRAINERS + "/{id}", UUID.randomUUID()).with(as(viewer)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void getById_malformedUuid_returns400() throws Exception {
        Trainer viewer = newTrainer();

        mockMvc.perform(get(TRAINERS + "/{id}", "esto-no-es-un-uuid").with(as(viewer)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getById_withoutToken_returns401() throws Exception {
        mockMvc.perform(get(TRAINERS + "/{id}", UUID.randomUUID()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void getById_ofDeletedAccount_returns404() throws Exception {
        Trainer gone = newTrainer();
        Trainer viewer = newTrainer();
        deleteAccount(gone, PASSWORD).andExpect(status().isNoContent());

        mockMvc.perform(get(TRAINERS + "/{id}", gone.getId()).with(as(viewer)))
                .andExpect(status().isNotFound());
    }

    @Test
    void getById_hasNoRateLimit_thirtyRequestsInARowAreAllServed() throws Exception {
        Trainer t = newTrainer();

        for (int i = 0; i < 30; i++) {
            mockMvc.perform(get(TRAINERS + "/{id}", t.getId()).with(as(t)))
                    .andExpect(status().isOk());
        }
    }

    // ======================================================================
    //  GET /trainers?name=  (búsqueda por prefijo)
    // ======================================================================

    @Test
    void search_findsByPrefixIgnoringCase_sortedByName_andReturnsOnlySummaries() throws Exception {
        String prefix = "s" + shortId();
        Trainer a = newTrainer(prefix + "a");
        Trainer b = newTrainer(prefix + "B");      // mayúscula a propósito
        Trainer c = newTrainer(prefix + "c");
        newTrainer("otro" + shortId());           // no debe salir
        Trainer viewer = newTrainer();

        // Prefijo en mayúsculas: la búsqueda no distingue
        mockMvc.perform(get(TRAINERS).param("name", prefix.toUpperCase()).with(as(viewer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                // Ordenados por nombre sin distinguir mayúsculas: a, B, c
                .andExpect(jsonPath("$[0].id").value(a.getId().toString()))
                .andExpect(jsonPath("$[1].id").value(b.getId().toString()))
                .andExpect(jsonPath("$[1].username").value(prefix + "B"))
                .andExpect(jsonPath("$[2].id").value(c.getId().toString()))
                // Solo el resumen: id, nombre y avatar
                .andExpect(jsonPath("$[0].avatar.id").value(Avatar.DEFAULT_ID))
                .andExpect(jsonPath("$[0].mail").doesNotExist())
                .andExpect(jsonPath("$[0].stats").doesNotExist());
    }

    @Test
    void search_exactNameAndLongerPrefix() throws Exception {
        String name = "n" + shortId();
        Trainer t = newTrainer(name);
        Trainer viewer = newTrainer();

        mockMvc.perform(get(TRAINERS).param("name", name).with(as(viewer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(t.getId().toString()));

        // Un prefijo MÁS largo que el nombre no encuentra nada
        mockMvc.perform(get(TRAINERS).param("name", name + "zzz").with(as(viewer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void search_noMatches_returnsEmptyListNot404() throws Exception {
        Trainer viewer = newTrainer();

        mockMvc.perform(get(TRAINERS).param("name", "zzzzzzzzqq").with(as(viewer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void search_returnsAtMost20_evenWithMoreMatches() throws Exception {
        String prefix = "p" + shortId();
        for (int i = 0; i < 22; i++) {
            newTrainer(prefix + String.format("%02d", i));
        }
        Trainer viewer = newTrainer();

        mockMvc.perform(get(TRAINERS).param("name", prefix).with(as(viewer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(20))
                // Orden alfabético: el primero es el 00 y el último de la lista el 19
                .andExpect(jsonPath("$[0].username").value(prefix + "00"))
                .andExpect(jsonPath("$[19].username").value(prefix + "19"));
    }

    @Test
    void search_wildcardCharactersAreNotWildcards() throws Exception {
        Trainer viewer = newTrainer();
        newTrainer();

        // "%%" y "_a" son texto literal: no pueden coincidir con "cualquier cosa"
        mockMvc.perform(get(TRAINERS).param("name", "%%").with(as(viewer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get(TRAINERS).param("name", "_t").with(as(viewer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void search_trimsSpacesAroundTheQuery() throws Exception {
        String name = "w" + shortId();
        Trainer t = newTrainer(name);
        Trainer viewer = newTrainer();

        mockMvc.perform(get(TRAINERS).param("name", "  " + name + "  ").with(as(viewer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(t.getId().toString()));
    }

    @Test
    void search_doesNotReturnDeletedAccounts() throws Exception {
        String name = "d" + shortId();
        Trainer gone = newTrainer(name);
        Trainer viewer = newTrainer();
        deleteAccount(gone, PASSWORD).andExpect(status().isNoContent());

        mockMvc.perform(get(TRAINERS).param("name", name).with(as(viewer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void search_invalidQueries_areRejected() throws Exception {
        Trainer viewer = newTrainer();

        // Falta el parámetro -> 400
        mockMvc.perform(get(TRAINERS).with(as(viewer)))
                .andExpect(status().isBadRequest());
        // Muy corto (mínimo 2) -> 422
        mockMvc.perform(get(TRAINERS).param("name", "a").with(as(viewer)))
                .andExpect(status().isUnprocessableContent());
        // Vacío / solo espacios -> 422
        mockMvc.perform(get(TRAINERS).param("name", "").with(as(viewer)))
                .andExpect(status().isUnprocessableContent());
        mockMvc.perform(get(TRAINERS).param("name", "   ").with(as(viewer)))
                .andExpect(status().isUnprocessableContent());
        // Más largo que USERNAME_MAX (50) -> 422
        mockMvc.perform(get(TRAINERS).param("name", "x".repeat(Trainer.USERNAME_MAX + 1)).with(as(viewer)))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void search_withoutToken_returns401() throws Exception {
        mockMvc.perform(get(TRAINERS).param("name", "ab"))
                .andExpect(status().isUnauthorized());
    }

    // ======================================================================
    //  PATCH /trainers/me  -> nombre de usuario
    // ======================================================================

    @Test
    void patch_emptyBody_changesNothing() throws Exception {
        Trainer t = newTrainer();

        patchMe(t, "{}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(t.getUsername()))
                .andExpect(jsonPath("$.mail").value(t.getMail()));
    }

    @Test
    void patch_username_changesItWithoutNeedingPassword_andIsVisibleEverywhere() throws Exception {
        Trainer t = newTrainer();
        Trainer viewer = newTrainer();
        String newName = "nuevo" + shortId();

        patchMe(t, "{\"username\":\"%s\"}".formatted(newName))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(newName));

        mockMvc.perform(get(TRAINERS + "/{id}", t.getId()).with(as(viewer)))
                .andExpect(jsonPath("$.username").value(newName));
        // Y la búsqueda encuentra el nombre nuevo y ya no el viejo
        mockMvc.perform(get(TRAINERS).param("name", newName).with(as(viewer)))
                .andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(get(TRAINERS).param("name", t.getUsername()).with(as(viewer)))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void patch_username_onlyChangingTheCase_isAllowedAndKeepsTheNewCase() throws Exception {
        Trainer t = newTrainer("a" + shortId());
        String upper = t.getUsername().toUpperCase();

        patchMe(t, "{\"username\":\"%s\"}".formatted(upper))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(upper));
    }

    @Test
    void patch_username_sameAsCurrent_isNotAConflictWithItself() throws Exception {
        Trainer t = newTrainer();

        patchMe(t, "{\"username\":\"%s\"}".formatted(t.getUsername()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(t.getUsername()));
    }

    @Test
    void patch_username_takenByAnotherTrainer_returns409_evenIfCaseDiffers() throws Exception {
        Trainer t = newTrainer();
        Trainer other = newTrainer();

        patchMe(t, "{\"username\":\"%s\"}".formatted(other.getUsername()))
                .andExpect(status().isConflict());
        patchMe(t, "{\"username\":\"%s\"}".formatted(other.getUsername().toUpperCase()))
                .andExpect(status().isConflict());

        // El nombre original no se tocó
        mockMvc.perform(get(ME).with(as(t)))
                .andExpect(jsonPath("$.username").value(t.getUsername()));
    }

    @Test
    void patch_username_trimsSpaces() throws Exception {
        Trainer t = newTrainer();
        String clean = "trim" + shortId();

        patchMe(t, "{\"username\":\"  %s  \"}".formatted(clean))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(clean));
    }

    @Test
    void patch_username_invalidValues_return422WithTheOffendingField() throws Exception {
        Trainer t = newTrainer();

        String[] invalid = {
                "a",                                   // muy corto
                "x".repeat(Trainer.USERNAME_MAX + 1),  // muy largo
                "con espacios",                        // espacio no permitido
                "ñandú",                               // carácter no permitido
                "mal@nombre",                          // @ no permitido
                "   "                                  // en blanco: tras recortar queda vacío (< 2)
        };
        for (String value : invalid) {
            rateLimitingInterceptor.reset(); // PATCH /me admite 5 por minuto y aquí hay 6 valores
            patchMe(t, "{\"username\":\"%s\"}".formatted(value))
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.invalidFields.username").exists());
        }
    }

    @Test
    void patch_unreadableJson_returns400() throws Exception {
        Trainer t = newTrainer();

        patchMe(t, "{no es json").andExpect(status().isBadRequest());
        patchMe(t, "[]").andExpect(status().isBadRequest());
        patchMe(t, "{\"username\": {\"a\": 1}}").andExpect(status().isBadRequest());
    }

    @Test
    void patch_withoutToken_returns401() throws Exception {
        mockMvc.perform(patch(ME).contentType(JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }

    // ======================================================================
    //  PATCH /trainers/me  -> avatar
    // ======================================================================

    @Test
    void patch_avatar_validId_changesIt() throws Exception {
        Trainer t = newTrainer();
        String other = anotherAvatarId();

        patchMe(t, "{\"avatar\":\"%s\"}".formatted(other))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avatar.id").value(other))
                .andExpect(jsonPath("$.avatar.url").value(Matchers.endsWith("/" + other + ".png")));

        mockMvc.perform(get(ME).with(as(t)))
                .andExpect(jsonPath("$.avatar.id").value(other));
    }

    @Test
    void patch_avatar_unknownId_returns404() throws Exception {
        Trainer t = newTrainer();

        patchMe(t, "{\"avatar\":\"no-existe-este-avatar\"}")
                .andExpect(status().isNotFound());
        // Sigue con el de antes
        mockMvc.perform(get(ME).with(as(t)))
                .andExpect(jsonPath("$.avatar.id").value(Avatar.DEFAULT_ID));
    }

    @Test
    void patch_avatar_invalidFormat_returns422() throws Exception {
        Trainer t = newTrainer();

        // Mayúsculas se normalizan a minúsculas, pero los símbolos no son válidos
        patchMe(t, "{\"avatar\":\"red!\"}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.invalidFields.avatar").exists());
        patchMe(t, "{\"avatar\":\"\"}")
                .andExpect(status().isUnprocessableContent());
        patchMe(t, "{\"avatar\":\"%s\"}".formatted("a".repeat(Avatar.ID_MAX_LEN + 1)))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void patch_avatar_isCaseInsensitive_becauseItIsNormalisedToLowercase() throws Exception {
        Trainer t = newTrainer();
        String other = anotherAvatarId();

        patchMe(t, "{\"avatar\":\"%s\"}".formatted(other.toUpperCase()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avatar.id").value(other));
    }

    @Test
    void patch_usernameAndAvatarTogether_changeBoth() throws Exception {
        Trainer t = newTrainer();
        String newName = "dos" + shortId();
        String other = anotherAvatarId();

        patchMe(t, "{\"username\":\"%s\",\"avatar\":\"%s\"}".formatted(newName, other))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(newName))
                .andExpect(jsonPath("$.avatar.id").value(other));
    }

    // ======================================================================
    //  PATCH /trainers/me  -> correo
    // ======================================================================

    @Test
    void patch_mail_withCorrectPassword_changesItAndNormalisesToLowercase() throws Exception {
        Trainer t = newTrainer();
        String newMail = "Nuevo" + shortId() + "@Test.Local";

        patchMe(t, "{\"mail\":\"%s\",\"currentPassword\":\"%s\"}".formatted(newMail, PASSWORD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mail").value(newMail.toLowerCase()));
    }

    @Test
    void patch_mail_withoutOrWithWrongPassword_returns400AndDoesNotChange() throws Exception {
        Trainer t = newTrainer();
        String newMail = "x" + shortId() + "@test.local";

        // Sin contraseña actual
        patchMe(t, "{\"mail\":\"%s\"}".formatted(newMail))
                .andExpect(status().isBadRequest());
        // Con contraseña incorrecta
        patchMe(t, "{\"mail\":\"%s\",\"currentPassword\":\"Incorrecta999\"}".formatted(newMail))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get(ME).with(as(t)))
                .andExpect(jsonPath("$.mail").value(t.getMail()));
    }

    @Test
    void patch_mail_takenByAnother_returns409() throws Exception {
        Trainer t = newTrainer();
        Trainer other = newTrainer();

        patchMe(t, "{\"mail\":\"%s\",\"currentPassword\":\"%s\"}".formatted(other.getMail(), PASSWORD))
                .andExpect(status().isConflict());
    }

    @Test
    void patch_mail_sameAsCurrent_isOk() throws Exception {
        Trainer t = newTrainer();

        patchMe(t, "{\"mail\":\"%s\",\"currentPassword\":\"%s\"}".formatted(t.getMail(), PASSWORD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mail").value(t.getMail()));
    }

    @Test
    void patch_mail_invalidFormat_returns422() throws Exception {
        Trainer t = newTrainer();

        patchMe(t, "{\"mail\":\"esto-no-es-un-correo\",\"currentPassword\":\"%s\"}".formatted(PASSWORD))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.invalidFields.mail").exists());
    }

    // ======================================================================
    //  PATCH /trainers/me  -> contraseña
    // ======================================================================

    @Test
    void patch_password_needsCurrentPassword() throws Exception {
        Trainer t = newTrainer();

        patchMe(t, "{\"newPassword\":\"NuevaClave123\"}")
                .andExpect(status().isBadRequest());
        patchMe(t, "{\"newPassword\":\"NuevaClave123\",\"currentPassword\":\"Incorrecta999\"}")
                .andExpect(status().isBadRequest());

        // La contraseña vieja sigue valiendo
        login(t.getUsername(), PASSWORD).andExpect(status().isOk());
    }

    @Test
    void patch_password_changesIt_killsOldRefreshTokens_andOldPasswordStopsWorking() throws Exception {
        Trainer t = newTrainer();
        String refreshBefore = JsonPath.read(bodyOf(login(t.getUsername(), PASSWORD).andExpect(status().isOk())),
                "$.refreshToken");

        patchMe(t, "{\"newPassword\":\"NuevaClave123\",\"currentPassword\":\"%s\"}".formatted(PASSWORD))
                .andExpect(status().isOk());

        // El refresh token anterior ya no sirve (si alguien robó la sesión, queda fuera)
        mockMvc.perform(post(API + "/auth/refresh").contentType(JSON)
                        .content("{\"refreshToken\":\"%s\"}".formatted(refreshBefore)))
                .andExpect(status().isUnauthorized());
        // La contraseña vieja ya no entra; la nueva sí
        login(t.getUsername(), PASSWORD).andExpect(status().isUnauthorized());
        login(t.getUsername(), "NuevaClave123").andExpect(status().isOk());
    }

    @Test
    void patch_password_invalidValues() throws Exception {
        Trainer t = newTrainer();

        // Menos de 8 caracteres -> 422
        patchMe(t, "{\"newPassword\":\"corta\",\"currentPassword\":\"%s\"}".formatted(PASSWORD))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.invalidFields.newPassword").exists());
        // Más de 72 caracteres -> 422
        patchMe(t, "{\"newPassword\":\"%s\",\"currentPassword\":\"%s\"}".formatted("a".repeat(73), PASSWORD))
                .andExpect(status().isUnprocessableContent());
        // 8 espacios: pasa el tamaño mínimo pero está en blanco -> 422 (@Pattern)
        patchMe(t, "{\"newPassword\":\"        \",\"currentPassword\":\"%s\"}".formatted(PASSWORD))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.invalidFields.newPassword").exists());
        // 40 caracteres que ocupan 80 bytes (BCrypt solo admite 72 bytes) -> 400
        patchMe(t, "{\"newPassword\":\"%s\",\"currentPassword\":\"%s\"}".formatted("ñ".repeat(40), PASSWORD))
                .andExpect(status().isBadRequest());
        // currentPassword demasiado larga -> 422
        patchMe(t, "{\"newPassword\":\"NuevaClave123\",\"currentPassword\":\"%s\"}".formatted("a".repeat(73)))
                .andExpect(status().isUnprocessableContent());

        // Nada de lo anterior cambió la contraseña
        login(t.getUsername(), PASSWORD).andExpect(status().isOk());
    }

    @Test
    void patch_usernameMailAndPasswordAtOnce_changesAll() throws Exception {
        Trainer t = newTrainer();
        String newName = "todo" + shortId();
        String newMail = newName + "@test.local";

        patchMe(t, "{\"username\":\"%s\",\"mail\":\"%s\",\"newPassword\":\"NuevaClave123\",\"currentPassword\":\"%s\"}"
                .formatted(newName, newMail, PASSWORD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(newName))
                .andExpect(jsonPath("$.mail").value(newMail));

        login(newName, "NuevaClave123").andExpect(status().isOk());
        login(newMail, "NuevaClave123").andExpect(status().isOk());
    }

    @Test
    void patch_failingValidationDoesNotApplyPartialChanges() throws Exception {
        Trainer t = newTrainer();
        Trainer other = newTrainer();
        String newName = "parcial" + shortId();

        // El nombre es válido y libre, pero el correo ya existe -> 409 y el nombre NO debe haber cambiado
        patchMe(t, "{\"username\":\"%s\",\"mail\":\"%s\",\"currentPassword\":\"%s\"}"
                .formatted(newName, other.getMail(), PASSWORD))
                .andExpect(status().isConflict());

        mockMvc.perform(get(ME).with(as(t)))
                .andExpect(jsonPath("$.username").value(t.getUsername()));
    }

    // ======================================================================
    //  DELETE /trainers/me
    // ======================================================================

    @Test
    void delete_wrongPassword_returns400_andAccountSurvives() throws Exception {
        Trainer t = newTrainer();

        deleteAccount(t, "Incorrecta999").andExpect(status().isBadRequest());

        mockMvc.perform(get(ME).with(as(t))).andExpect(status().isOk());
    }

    @Test
    void delete_invalidBodies() throws Exception {
        Trainer t = newTrainer();

        // Sin cuerpo -> 400
        mockMvc.perform(post(ME + "/delete").with(as(t))).andExpect(status().isBadRequest());
        // Contraseña en blanco -> 422
        mockMvc.perform(post(ME + "/delete").with(as(t)).contentType(JSON).content("{\"password\":\"\"}"))
                .andExpect(status().isUnprocessableContent());
        // Contraseña de más de 72 caracteres -> 422
        mockMvc.perform(post(ME + "/delete").with(as(t)).contentType(JSON)
                        .content("{\"password\":\"%s\"}".formatted("a".repeat(73))))
                .andExpect(status().isUnprocessableContent());
        // Sin token -> 401
        mockMvc.perform(post(ME + "/delete").contentType(JSON).content("{\"password\":\"%s\"}".formatted(PASSWORD)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void delete_ok_returns204_anonymisesAccount_andFreesTheUsername() throws Exception {
        Trainer t = newTrainer();
        Trainer viewer = newTrainer();
        String name = t.getUsername();

        deleteAccount(t, PASSWORD).andExpect(status().isNoContent());

        // La cuenta ya no existe para nadie
        mockMvc.perform(get(ME).with(as(t))).andExpect(status().isNotFound());
        mockMvc.perform(get(TRAINERS + "/{id}", t.getId()).with(as(viewer))).andExpect(status().isNotFound());
        // No se puede iniciar sesión
        login(name, PASSWORD).andExpect(status().isUnauthorized());
        // El nombre queda libre: otra persona puede registrarlo
        Trainer reuse = newTrainer(name);
        assertThat(reuse.getId()).isNotEqualTo(t.getId());
    }

    @Test
    void delete_twice_secondAttemptIs404() throws Exception {
        Trainer t = newTrainer();

        deleteAccount(t, PASSWORD).andExpect(status().isNoContent());
        deleteAccount(t, PASSWORD).andExpect(status().isNotFound());
    }

    @Test
    void delete_removesTeamsAndRefreshTokens() throws Exception {
        Trainer t = newTrainer();
        createTeam(t, TEAM_CHARIZARD);
        createTeam(t, TEAM_VENUSAUR);
        String refresh = JsonPath.read(bodyOf(login(t.getUsername(), PASSWORD).andExpect(status().isOk())),
                "$.refreshToken");

        deleteAccount(t, PASSWORD).andExpect(status().isNoContent());

        mockMvc.perform(get(API + "/me/teams").with(as(t)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(post(API + "/auth/refresh").contentType(JSON)
                        .content("{\"refreshToken\":\"%s\"}".formatted(refresh)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void delete_removesFriendshipsAndFriendRequests() throws Exception {
        Trainer t = newTrainer();
        Trainer friend = newTrainer();
        Trainer requester = newTrainer();
        makeFriends(t, friend);
        mockMvc.perform(post(API + "/me/friend-requests").with(as(requester)).contentType(JSON)
                        .content("{\"trainerId\":\"%s\"}".formatted(t.getId())))
                .andExpect(status().isCreated());

        deleteAccount(t, PASSWORD).andExpect(status().isNoContent());

        mockMvc.perform(get(API + "/me/friends").with(as(friend)))
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get(API + "/me/friend-requests").param("direction", "OUT").with(as(requester)))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void delete_withActiveBattle_returns409_andAccountTeamAndBattleSurvive() throws Exception {
        Trainer t = newTrainer();
        Trainer rival = newTrainer();
        UUID teamT = createTeam(t, TEAM_CHARIZARD);
        UUID teamRival = createTeam(rival, TEAM_BLASTOISE);
        UUID battleId = startBattle(t, teamT, rival, teamRival);

        deleteAccount(t, PASSWORD)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        // La cuenta, el equipo y el combate siguen intactos
        mockMvc.perform(get(ME).with(as(t))).andExpect(status().isOk());
        mockMvc.perform(get(API + "/me/teams/{id}", teamT).with(as(t))).andExpect(status().isOk());
        mockMvc.perform(get(API + "/battles/{id}", battleId).with(as(t)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phase").value("waiting-actions"));

        // Tras rendirse sí puede darse de baja
        mockMvc.perform(post(API + "/battles/{id}/forfeit", battleId).with(as(t)))
                .andExpect(status().isNoContent());
        deleteAccount(t, PASSWORD).andExpect(status().isNoContent());
    }

    // OJO: este test documenta el comportamiento CORRECTO (hallazgo P13 / R2 de la revisión).
    // Con el código del zip 9e24bad8 FALLA, porque deleteTrainer cancela las invitaciones ANTES de
    // comprobar el combate en curso. Pasa en cuanto se reordene (comprobar combate -> BD -> cancelar al final).
    @Test
    void delete_rejectedBecauseOfActiveBattle_mustNotCancelPendingInvites() throws Exception {
        Trainer t = newTrainer();
        Trainer rival = newTrainer();
        Trainer invited = newTrainer();
        UUID teamT = createTeam(t, TEAM_CHARIZARD);
        UUID teamRival = createTeam(rival, TEAM_BLASTOISE);
        // Primero invita (estando ya en combate no podría) y luego empieza un combate con otro
        String inviteId = JsonPath.read(bodyOf(mockMvc.perform(post(API + "/me/battle-invites").with(as(t))
                        .contentType(JSON)
                        .content("{\"trainerId\":\"%s\",\"teamId\":\"%s\"}".formatted(invited.getId(), teamT))
                ).andExpect(status().isCreated())), "$.id");
        startBattle(t, teamT, rival, teamRival);

        deleteAccount(t, PASSWORD).andExpect(status().isConflict());

        // El usuario conserva su cuenta, y por tanto también su invitación pendiente
        mockMvc.perform(get(API + "/me/battle-invites/{id}", inviteId).with(as(t)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("pending"));
    }

    @Test
    void delete_cancelsPendingBattleInvitesSentAndReceived() throws Exception {
        Trainer t = newTrainer();
        Trainer other = newTrainer();
        Trainer third = newTrainer();
        UUID teamT = createTeam(t, TEAM_CHARIZARD);
        createTeam(other, TEAM_BLASTOISE);
        UUID teamThird = createTeam(third, TEAM_VENUSAUR);
        // t invita a other, third invita a t
        String sentByT = JsonPath.read(bodyOf(mockMvc.perform(post(API + "/me/battle-invites").with(as(t))
                .contentType(JSON)
                .content("{\"trainerId\":\"%s\",\"teamId\":\"%s\"}".formatted(other.getId(), teamT))
        ).andExpect(status().isCreated())), "$.id");
        String receivedByT = JsonPath.read(bodyOf(mockMvc.perform(post(API + "/me/battle-invites").with(as(third))
                .contentType(JSON)
                .content("{\"trainerId\":\"%s\",\"teamId\":\"%s\"}".formatted(t.getId(), teamThird))
        ).andExpect(status().isCreated())), "$.id");

        deleteAccount(t, PASSWORD).andExpect(status().isNoContent());

        mockMvc.perform(get(API + "/me/battle-invites/{id}", sentByT).with(as(other)))
                .andExpect(jsonPath("$.status").value("cancelled"));
        mockMvc.perform(get(API + "/me/battle-invites/{id}", receivedByT).with(as(third)))
                .andExpect(jsonPath("$.status").value("cancelled"));
    }

    // ======================================================================
    //  Auxiliares
    // ======================================================================

    private org.springframework.test.web.servlet.ResultActions patchMe(Trainer t, String json) throws Exception {
        return mockMvc.perform(patch(ME).with(as(t)).contentType(JSON).content(json));
    }

    private org.springframework.test.web.servlet.ResultActions deleteAccount(Trainer t, String password) throws Exception {
        return mockMvc.perform(post(ME + "/delete").with(as(t)).contentType(JSON)
                .content("{\"password\":\"%s\"}".formatted(password)));
    }

    private org.springframework.test.web.servlet.ResultActions login(String identifier, String password) throws Exception {
        return mockMvc.perform(post(API + "/auth/login").contentType(JSON)
                .content("{\"identifier\":\"%s\",\"password\":\"%s\"}".formatted(identifier, password)));
    }

    // Un avatar distinto del de por defecto (el catálogo se carga al arrancar la aplicación)
    private String anotherAvatarId() {
        List<AvatarResponse> all = avatarService.list();
        return all.stream().map(AvatarResponse::id)
                .filter(id -> !id.equals(Avatar.DEFAULT_ID))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Hace falta al menos un avatar además del de por defecto"));
    }

    // a envía solicitud y b la acepta
    private void makeFriends(Trainer a, Trainer b) throws Exception {
        String requestId = JsonPath.read(bodyOf(mockMvc.perform(post(API + "/me/friend-requests").with(as(a))
                .contentType(JSON).content("{\"trainerId\":\"%s\"}".formatted(b.getId()))
        ).andExpect(status().isCreated())), "$.id");
        mockMvc.perform(post(API + "/me/friend-requests/{id}/accept", requestId).with(as(b)))
                .andExpect(status().isCreated());
    }

    // ---- Recuperados de trabajo sin commit (blobs huérfanos de git) ----

    @Test
    void login_returnsAccessTokenAndRefreshToken() throws Exception {
        Trainer t = newTrainer();

        login(t.getUsername(), PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                // El campo se llamaba "token" antes
                .andExpect(jsonPath("$.token").doesNotExist());
    }



    @Test
    void getByUsername_returnsTheSummary_ignoringCase() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();

        mockMvc.perform(get(TRAINERS + "/by-username/{u}", b.getUsername()).with(as(a)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(b.getId().toString()))
                .andExpect(jsonPath("$.username").value(b.getUsername()))
                .andExpect(jsonPath("$.avatar.id").exists())
                .andExpect(jsonPath("$.avatar.url").exists());
        // Sin distinguir mayúsculas
        mockMvc.perform(get(TRAINERS + "/by-username/{u}", b.getUsername().toUpperCase()).with(as(a)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(b.getId().toString()));
    }

    @Test
    void getByUsername_unknownOrDeletedReturns404_noTokenReturns401_tooLongReturns422() throws Exception {
        Trainer a = newTrainer();
        Trainer gone = newTrainer();
        trainerService.deleteTrainer(gone.getId(),
                new gal.usc.etse.es.servicios.model.dto.DeleteAccountRequest(PASSWORD));

        mockMvc.perform(get(TRAINERS + "/by-username/{u}", "noexiste" + shortId()).with(as(a)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(TRAINERS + "/by-username/{u}", gone.getUsername()).with(as(a)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(TRAINERS + "/by-username/{u}", a.getUsername()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get(TRAINERS + "/by-username/{u}", "x".repeat(Trainer.USERNAME_MAX + 1)).with(as(a)))
                .andExpect(status().isUnprocessableContent());
    }

    // ---- Recuperados de trabajo sin commit (blobs huérfanos de git) ----



}
