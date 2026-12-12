package gal.usc.etse.es.servicios.repository;

import gal.usc.etse.es.servicios.model.entity.Avatar;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AvatarRepository extends JpaRepository<Avatar, String> {

}
