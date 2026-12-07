package gal.usc.etse.es.servicios.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Embeddable
@Getter
@Setter
public class HeadToHead {

    @Column(nullable = false)
    private int trainer1Wins = 0;

    @Column(nullable = false)
    private int trainer2Wins = 0;

    // Añade victoria al contador del ganador
    public void addWin(boolean trainer1Won) {
        if (trainer1Won) trainer1Wins++; else trainer2Wins++;
    }
}

