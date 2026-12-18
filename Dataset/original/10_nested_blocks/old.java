public class Grader {
    public String grade(int score) {
        if (score >= 90) {
            return "A";
        } else if (score >= 80) {
            return "B";
        } else {
            for (int i = 0; i < 3; i++) {
                System.out.println("retry " + i);
            }
            return "F";
        }
    }
}
