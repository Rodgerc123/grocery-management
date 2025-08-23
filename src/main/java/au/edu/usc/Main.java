package au.edu.usc;

import java.nio.file.Files;   // for Files.readAllLines
import java.nio.file.Path;    // for Path.of
import java.util.List;        // holds lines of each input file



/**
 * Entry point. Per spec, process MULTIPLE input files in sequence.
 * For each file:
 *  - read all lines
 *  - pass to Simulator#run
 *  - print the returned output block
 *   * If a file triggers an exception or NA state, we print only "Profit/Loss: NA" for that file.
 */
public class Main {
    public static void main(String[] args) {

        //Test print of working directory when program begins (remove later)
        System.out.println("CWD: " + System.getProperty("user.dir"));

        // If no args given, tell the user how to run it and exit
        if (args.length == 0) {
            System.err.println("Usage: java -jar app.jar <input1.txt> <input2.txt> ...");
            System.exit(1);
        }

        // Loop over all provided file paths
        for (int i = 0; i < args.length; i++) {
            String path = args[i];
            try {
                // Read every line from the given file
                List<String> lines = Files.readAllLines(Path.of(path));

                // Create a fresh simulator per file (sim state is per-file)
                Simulator sim = new Simulator();

                // Run the simulation and capture output text
                String out = sim.run(lines);

                // Print the simulation output for this file
                System.out.print(out);
            } catch (Exception e) {
                // Any unexpected issue → safest per spec is to print NA
                System.out.println("Profit/Loss: NA");
            }

            // Blank line between different files’ outputs (cosmetic)
            if (i < args.length - 1) System.out.println();
        }
    }
}