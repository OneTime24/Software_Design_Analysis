package Final_Prep;

abstract class person{

    private String name;
    private int age;

    person(String name, int age){

        this.name=name;
        this.age=age;

    }

    abstract void print_unique();

    public void display(){
        System.out.println("Name: "+name+"\nAge: "+age);
    }

}


class teacher extends person{

    private String department;

    teacher(String name, int age, String department){
        super(name,age);
        this.department=department;
    }


    @Override
    public void display(){

        super.display();
        System.out.println("Department : "+department);
    }

    @Override
    void print_unique() {
        System.out.println("Printing the unique for abstract class testing.....: "+department);
    }
}

class student extends person{

    private String grade;

    student(String name, int age, String grade){
        super(name,age);
        this.grade=grade;
    }

    @Override
    public void display(){

        super.display();
        System.out.println("Class: "+grade);
    }
    @Override
    void print_unique() {
        System.out.println("Printing the unique for abstract class testing.....: "+grade);
    }

}




public class abstraction {
    


    public static void main(String [] arg){

    
        person[] total={
            new student("Ali", 19, "Eleven"),
            new student("Ahmed", 12, "sixth"),
            new student("Baneen", 22, "Twelth"),

            new teacher("Sir Bilal",30,"Computer Science"),
            new teacher("Sir Sameed",36,"Computer Science"),
            new teacher("Mam Zia",29,"Humanities")
        };

        for(person p : total){

            p.display();
        }
}

}
