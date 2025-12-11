import java.sql.*;
import java.util.Scanner;

public class VotingApp {
    static final String URL = "jdbc:mysql://localhost:3306/voting_db";
    static final String USER = "root";
    static final String PASS = ""; // set if any
    static Scanner sc = new Scanner(System.in);

    public static void main(String[] args) {
        try (Connection conn = DriverManager.getConnection(URL, USER, PASS)) {
            while (true) {
                System.out.println("\n=== Voting App ===");
                System.out.println("1. Add Candidate");
                System.out.println("2. Add Voter");
                System.out.println("3. Cast Vote");
                System.out.println("4. Show Results");
                System.out.println("5. List Candidates");
                System.out.println("6. List Voters");
                System.out.println("7. Exit");
                System.out.print("Choose: ");
                int ch = Integer.parseInt(sc.nextLine().trim());
                switch (ch) {
                    case 1: addCandidate(conn); break;
                    case 2: addVoter(conn); break;
                    case 3: castVote(conn); break;
                    case 4: showResults(conn); break;
                    case 5: listCandidates(conn); break;
                    case 6: listVoters(conn); break;
                    case 7: System.out.println("Bye"); return;
                    default: System.out.println("Invalid"); 
                }
            }
        } catch (Exception e) {
            System.out.println("Error: " + e.getMessage());
            e.printStackTrace();
        }
    }

    static void addCandidate(Connection conn) throws SQLException {
        System.out.print("Candidate name: ");
        String name = sc.nextLine().trim();
        System.out.print("Party (or press enter): ");
        String party = sc.nextLine().trim();
        String sql = "INSERT INTO candidates(name, party) VALUES(?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, name);
            ps.setString(2, party.isEmpty() ? null : party);
            ps.executeUpdate();
            System.out.println("Candidate added.");
        }
    }

    static void addVoter(Connection conn) throws SQLException {
        System.out.print("Voter ID (unique): ");
        String vid = sc.nextLine().trim();
        System.out.print("Name: ");
        String name = sc.nextLine().trim();
        String sql = "INSERT INTO voters(voter_id, name) VALUES(?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, vid);
            ps.setString(2, name);
            ps.executeUpdate();
            System.out.println("Voter added.");
        } catch (SQLIntegrityConstraintViolationException ex) {
            System.out.println("Voter ID already exists.");
        }
    }

    // CAST VOTE: transaction-safe (check has_voted -> mark voted -> increment candidate)
    static void castVote(Connection conn) throws SQLException {
        System.out.print("Enter your Voter ID: ");
        String vid = sc.nextLine().trim();

        // Find voter
        String qVoter = "SELECT id, has_voted FROM voters WHERE voter_id = ?";
        try (PreparedStatement psV = conn.prepareStatement(qVoter)) {
            psV.setString(1, vid);
            try (ResultSet rs = psV.executeQuery()) {
                if (!rs.next()) {
                    System.out.println("Voter not found.");
                    return;
                }
                int voterDbId = rs.getInt("id");
                int hasVoted = rs.getInt("has_voted");
                if (hasVoted == 1) {
                    System.out.println("You have already voted.");
                    return;
                }

                // list candidates
                listCandidates(conn);
                System.out.print("Enter candidate id to vote: ");
                int cid = Integer.parseInt(sc.nextLine().trim());

                // Transaction: update votes and set has_voted
                try {
                    conn.setAutoCommit(false);
                    String updVotes = "UPDATE candidates SET votes = votes + 1 WHERE id = ?";
                    try (PreparedStatement ps1 = conn.prepareStatement(updVotes)) {
                        ps1.setInt(1, cid);
                        int u = ps1.executeUpdate();
                        if (u == 0) throw new SQLException("Candidate not found.");
                    }

                    String markVoter = "UPDATE voters SET has_voted = 1 WHERE id = ?";
                    try (PreparedStatement ps2 = conn.prepareStatement(markVoter)) {
                        ps2.setInt(1, voterDbId);
                        ps2.executeUpdate();
                    }

                    conn.commit();
                    System.out.println("Vote cast successfully. Thank you!");
                } catch (Exception ex) {
                    conn.rollback();
                    System.out.println("Vote failed: " + ex.getMessage());
                } finally {
                    conn.setAutoCommit(true);
                }
            }
        }
    }

    static void showResults(Connection conn) throws SQLException {
        String sql = "SELECT id, name, party, votes FROM candidates ORDER BY votes DESC";
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            System.out.println("\n--- Results ---");
            while (rs.next()) {
                System.out.printf("ID:%d  %s (%s) -> %d votes\n",
                        rs.getInt("id"),
                        rs.getString("name"),
                        rs.getString("party")==null?"-":rs.getString("party"),
                        rs.getInt("votes"));
            }
        }
    }

    static void listCandidates(Connection conn) throws SQLException {
        String sql = "SELECT id, name, party, votes FROM candidates";
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            System.out.println("\nCandidates:");
            while (rs.next()) {
                System.out.printf("%d) %s [%s] -> %d\n",
                        rs.getInt("id"),
                        rs.getString("name"),
                        rs.getString("party")==null?"-":rs.getString("party"),
                        rs.getInt("votes"));
            }
        }
    }

    static void listVoters(Connection conn) throws SQLException {
        String sql = "SELECT id, voter_id, name, has_voted FROM voters";
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            System.out.println("\nVoters:");
            while (rs.next()) {
                System.out.printf("%d) %s - %s (voted: %s)\n",
                        rs.getInt("id"),
                        rs.getString("voter_id"),
                        rs.getString("name"),
                        rs.getInt("has_voted")==1?"YES":"NO");
            }
        }
    }
}
