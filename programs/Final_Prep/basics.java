
package Final_Prep;

import java.util.Scanner;
import java.util.ArrayList;



// BASIC atm workflow...
class screen{

    public void display(String msg){

        System.out.println(msg);
    }
}

class keypad{

    public int getpin(){

        System.out.println("Enter Pin....");

        Scanner sc=new Scanner(System.in);

        int pin=sc.nextInt();

        return pin;
    }
}



class atm{


    private screen screen;
    private keypad keyp;

    public atm(){

        this.screen=new screen();
        keyp=new keypad();


    }


    public void start(){
        
        int pin=keyp.getpin();

        screen.display("Pin ENtered: "+pin);

    }
}


public class basics{

    public static void main(String [] args){

        Scanner sc=new Scanner(System.in);



        String name=sc.nextLine();



        int age=sc.nextInt();

        float gpa=sc.nextFloat();


        System.out.println("Name: "+name+"\nAge: "+age+"\nGPA: "+gpa);

        ArrayList<String> courses = new ArrayList<>();

    courses.add("DSA");
    courses.add("LINEAR");
    courses.add("SDA");

    boolean found = false;

    for (int i = 0; i < courses.size(); i++) {

        if (courses.get(i).equals("SDA")) {
            System.out.println("SDA IS IN THE COURSE...");
            found = true;
            break;
        }
    }

    if (!found) {
        System.out.println("SDA is not in the course...");
    }


    System.out.println("-------------------New program atm work ---------------------");

    atm a1=new atm();
    a1.start();
    }
}
