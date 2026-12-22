package co.tumipay.payin.infrastructure.adapter.out.persistence.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/** Solo lectura para JPA: se escribe con un upsert, porque dos órdenes simultáneas pueden traer al mismo pagador. */
@Entity
@Immutable
@Table(name = "payers")
public class PayerEntity {

    @Id
    private UUID id;
    private String documentType;
    private String documentNumber;
    private String fullName;
    private String email;

    protected PayerEntity() {
    }

    public String getDocumentType() {
        return documentType;
    }

    public String getDocumentNumber() {
        return documentNumber;
    }

    public String getFullName() {
        return fullName;
    }

    public String getEmail() {
        return email;
    }
}
