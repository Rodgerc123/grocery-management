package au.edu.usc;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Verifies the final output block for each provided input file.
 * NOTE: input_01 should show Apple: 5 (returns do NOT add back to inventory).
 */
public class SimulatorExactOutputsTest {

    @Test
    void input01_to_input05_match_expected() throws Exception {
        // Expected strings (the final "" ensures a trailing newline)
        Map<String, String> expected = Map.of(
                "inputs/input_01.txt",
                String.join("\n",
                        "Apple: 5",
                        "Peer: 20",
                        "Profit/Loss: $74.00",
                        ""  // trailing newline
                ),
                "inputs/input_02.txt",
                String.join("\n",
                        "Apple: 15",
                        "Orange: 15",
                        "Profit/Loss: $-21.50",
                        ""
                ),
                "inputs/input_03.txt",
                String.join("\n",
                        "Apple: 6",
                        "Profit/Loss: $6.50",
                        ""
                ),
                "inputs/input_04.txt",
                String.join("\n",
                        "Apple: 8",
                        "Banana: 25",
                        "Profit/Loss: $-10.30",
                        ""
                ),
                "inputs/input_05.txt",
                // NA case: when NA, inventory lines don't matter — we assert just the NA line.
                String.join("\n",
                        "Profit/Loss: NA",
                        ""
                )
        );

        for (String path : expected.keySet()) {
            List<String> lines = Files.readAllLines(Path.of(path));
            Simulator sim = new Simulator();
            String out = sim.run(lines);
            assertEquals(expected.get(path), out, "Mismatch for " + path);
        }
    }
}