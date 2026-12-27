package live.krikbuzz;

import jakarta.persistence.*;

@Entity
@Table(name = "accounts")
class Account {
    @Id String email;
    @Column(nullable = false) String name;
    @Column(nullable = false) String passwordHash;
    @Column(nullable = false) String role;

    protected Account() {}

    Account(String email, String name, String passwordHash, String role) {
        this.email = email;
        this.name = name;
        this.passwordHash = passwordHash;
        this.role = role;
    }
}
