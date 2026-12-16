package gal.usc.etse.es.servicios.security;

import gal.usc.etse.es.servicios.model.entity.Trainer;
import gal.usc.etse.es.servicios.repository.TrainerRepository;
import java.util.Locale;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class TrainerUserDetailsService implements UserDetailsService {
  private final TrainerRepository trainerRepository;

  public TrainerUserDetailsService(TrainerRepository trainerRepository) {
    this.trainerRepository = trainerRepository;
  }

  // Método para obtener un UserDetails a partir de un usuario
  @Override
  public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {

    // Los nombres de usuario los normalizamos todos a lowercase
    String cleanUsername = username.trim().toLowerCase(Locale.ROOT);

    Trainer t;

    // Permitimos hacerlo por email o por nombre de usuario
    if (cleanUsername.contains("@")) {
      t =
          trainerRepository
              .findByMailAndDeletedAtIsNull(cleanUsername)
              .orElseThrow(() -> new UsernameNotFoundException("Entrenador no encontrado"));
    } else {
      t =
          trainerRepository
              .findByUsernameLowerAndDeletedAtIsNull(cleanUsername)
              .orElseThrow(() -> new UsernameNotFoundException("Entrenador no encontrado"));
    }

    // Construimos el UserDetails
    return User.builder()
        .username(t.getId().toString()) // Metemos en el token el UUID, no el nombre
        .password(t.getPasswordHash()) // Contraseña cifrada con BCrypt
        .roles(t.getRole()) // Rol fijo USER, no hay más
        .disabled(
            t
                .isDeleted()) // Comprobamos que no está desactivado (realmente ya lo hacen las
                              // consultas a la BD)
        .build();
  }
}
