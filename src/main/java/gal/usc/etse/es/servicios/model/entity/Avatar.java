package gal.usc.etse.es.servicios.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "avatars")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Avatar {

    public static final String DEFAULT_ID = "red";
    public static final int ID_MAX_LEN = 50;

    @Id
    @Column(length = ID_MAX_LEN)
    private String id;

    public Avatar(String id) {
        this.id = id;
    }
}
