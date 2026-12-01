



class student{

    String name;

    public void intro(){
        System.out.println("My name is " + name);
    }
}



public class basic1{

    public static void main(String[] args){

        student s1=new student();

        s1.name="meowitfy";

        s1.intro();
    }
}