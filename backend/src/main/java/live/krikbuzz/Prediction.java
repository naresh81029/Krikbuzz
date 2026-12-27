package live.krikbuzz;

import jakarta.persistence.*;

@Entity
@Table(name = "predictions", uniqueConstraints = @UniqueConstraint(columnNames = {"fan", "innings", "over_number"}))
class Prediction {
    @Id @GeneratedValue Long id;
    @Column(nullable = false) String fan;
    int innings;
    @Column(name = "over_number") int overNumber;
    int bucket;
    Integer points;

    protected Prediction() {}

    Prediction(String fan, int innings, int over, int bucket) {
        this.fan = fan;
        this.innings = innings;
        this.overNumber = over;
        this.bucket = bucket;
    }
}
