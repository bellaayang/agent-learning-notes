package agent;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import java.util.List;
import java.util.Optional;

/** The shape of the JSON we want back from the model. */
public class Meeting {

    @JsonPropertyDescription("Date in yyyy-MM-dd. Null if not mentioned. Do not guess.")
    public Optional<String> date;

    @JsonPropertyDescription("24-hour time in HH:mm. Null if not mentioned. Do not guess.")
    public Optional<String> time;

    @JsonPropertyDescription("Names of the other participants. Empty if none are mentioned.")
    public List<String> people;

    @JsonPropertyDescription("What the meeting is about.")
    public String event;
}
