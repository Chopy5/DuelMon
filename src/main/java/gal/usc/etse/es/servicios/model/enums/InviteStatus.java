package gal.usc.etse.es.servicios.model.enums;

public enum InviteStatus {
    PENDING,
    ACCEPTED,
    DECLINED,
    CANCELLED,   // la cancela quien la envió (o se anula sola si el equipo del retador desaparece)
    EXPIRED
}
