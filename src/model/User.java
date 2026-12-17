package model;

public class User {

    private String fullName;
    private String username;
    private String email;
    private String password;
    private String cnic;

    public User(String fullName, String username, String email, String password, String cnic) {
        this.fullName = fullName;
        this.username = username;
        this.email = email;
        this.password = password;
        this.cnic = cnic;
    }

    public User(String fullName, String username, String email, String password) {
        this(fullName, username, email, password, "");
    }

    public String getFullName() { return fullName; }
    public String getUsername() { return username; }
    public String getEmail() { return email; }
    public String getPassword() { return password; }
    public String getCnic() { return cnic; }
}