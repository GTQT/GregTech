package gregtech.safety;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.InnerClassNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.MultiANewArrayInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class ServerLinkageIndex {

    private static final String SIDE_ONLY = "Lnet/minecraftforge/fml/relauncher/SideOnly;";
    private static final int PARSE_FLAGS = ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES;
    private static final Pattern DESCRIPTOR_TYPE = Pattern.compile("L([^;]+);");

    private final Set<String> clientClasses = new HashSet<>();
    private final Set<String> clientMembers = new HashSet<>();
    private final Map<String, String> enclosingClass = new HashMap<>();
    private final Map<String, String> enclosingMethod = new HashMap<>();
    final Set<String> references = new TreeSet<>();
    final Set<String> violations = new TreeSet<>();

    void add(ClassReader reader) {
        ClassNode owner = new ClassNode();
        reader.accept(owner, PARSE_FLAGS | ClassReader.SKIP_CODE);
        if (clientOnly(owner.visibleAnnotations)) clientClasses.add(owner.name);
        if (owner.outerClass != null) {
            enclosingClass.put(owner.name, owner.outerClass);
            if (owner.outerMethod != null) {
                enclosingMethod.put(owner.name, member(owner.outerClass, owner.outerMethod, owner.outerMethodDesc));
            }
        }
        for (InnerClassNode inner : owner.innerClasses) {
            if (owner.name.equals(inner.name) && inner.outerName != null) {
                enclosingClass.putIfAbsent(owner.name, inner.outerName);
            }
        }
        for (FieldNode field : owner.fields) {
            if (clientOnly(field.visibleAnnotations)) clientMembers.add(member(owner.name, field.name, field.desc));
        }
        for (MethodNode method : owner.methods) {
            if (clientOnly(method.visibleAnnotations)) {
                clientMembers.add(member(owner.name, method.name, method.desc));
            }
        }
    }

    void inspect(ClassReader reader) {
        if (clientContext(reader.getClassName())) return;
        ClassNode owner = new ClassNode();
        reader.accept(owner, PARSE_FLAGS);
        checkType(owner.name + " extends ", owner.superName, violations);
        for (String type : owner.interfaces) {
            checkType(owner.name + " implements ", type, violations);
        }

        char[] scratch = new char[reader.getMaxStringLength()];
        for (int i = 1; i < reader.getItemCount(); i++) {
            int offset = reader.getItem(i);
            if (offset != 0 && reader.readByte(offset - 1) == 7) {
                checkType(owner.name + " constant pool -> ", reader.readUTF8(offset, scratch), references);
            }
        }
        for (FieldNode field : owner.fields) {
            if (!clientOnly(field.visibleAnnotations)) {
                checkType(owner.name + "." + field.name + " signature -> ", field.desc, violations);
            }
        }
        for (MethodNode method : owner.methods) {
            if (clientOnly(method.visibleAnnotations)) continue;
            String from = owner.name + "." + method.name + method.desc;
            // Forge strips the annotated method, while javac may keep its synthetic bridge or lambda.
            if ((method.access & Opcodes.ACC_SYNTHETIC) == 0) {
                checkType(from + " signature -> ", method.desc, violations);
            }
            // A shared method may perform a physical or logical side check before calling client code.
            // Include the caller and target in the report so those guards can be reviewed individually.
            Set<String> findings = "<clinit>".equals(method.name) ? violations : references;
            for (AbstractInsnNode instruction : method.instructions.toArray()) {
                inspectInstruction(from + " -> ", instruction, findings);
            }
        }
    }

    private boolean clientContext(String type) {
        for (String enclosing = type; enclosing != null; enclosing = enclosingClass.get(enclosing)) {
            if (clientClasses.contains(enclosing) || clientMembers.contains(enclosingMethod.get(enclosing))) {
                return true;
            }
        }
        return false;
    }

    private void inspectInstruction(String from, AbstractInsnNode instruction, Set<String> findings) {
        if (instruction instanceof FieldInsnNode field) {
            checkMember(from, field.owner, field.name, field.desc, findings);
        } else if (instruction instanceof MethodInsnNode call) {
            checkMember(from, call.owner, call.name, call.desc, findings);
        } else if (instruction instanceof TypeInsnNode type) {
            checkType(from, type.desc, findings);
        } else if (instruction instanceof MultiANewArrayInsnNode array) {
            checkType(from, array.desc, findings);
        } else if (instruction instanceof LdcInsnNode constant) {
            checkConstant(from, constant.cst, findings);
        } else if (instruction instanceof InvokeDynamicInsnNode call) {
            checkType(from + "invokedynamic ", call.desc, findings);
            checkConstant(from + "bootstrap ", call.bsm, findings);
            for (Object argument : call.bsmArgs) {
                checkConstant(from + "bootstrap argument ", argument, findings);
            }
        }
    }

    private void checkConstant(String from, Object value, Set<String> findings) {
        if (value instanceof Type type) {
            checkType(from, type.getDescriptor(), findings);
        } else if (value instanceof Handle handle) {
            checkMember(from, handle.getOwner(), handle.getName(), handle.getDesc(), findings);
        }
    }

    private void checkMember(String from, String owner, String name, String desc, Set<String> findings) {
        String target = member(owner, name, desc);
        if (clientMembers.contains(target) || clientType(owner) || clientType(desc)) findings.add(from + target);
    }

    private void checkType(String from, String type, Set<String> findings) {
        if (type != null && clientType(type)) findings.add(from + type);
    }

    private boolean clientType(String type) {
        if (clientClass(type)) return true;
        Matcher names = DESCRIPTOR_TYPE.matcher(type);
        while (names.find()) {
            if (clientClass(names.group(1))) return true;
        }
        return false;
    }

    private boolean clientClass(String name) {
        // Forge 1.12.2 keeps ModelResourceLocation on both sides for common block model identifiers.
        return clientClasses.contains(name) || name.startsWith("org/lwjgl/") ||
                (name.startsWith("net/minecraft/client/") &&
                        !name.equals("net/minecraft/client/renderer/block/model/ModelResourceLocation"));
    }

    private static String member(String owner, String name, String descriptor) {
        return owner + "." + name + ":" + descriptor;
    }

    private static boolean clientOnly(List<AnnotationNode> annotations) {
        if (annotations == null) return false;
        for (AnnotationNode annotation : annotations) {
            if (SIDE_ONLY.equals(annotation.desc) && "CLIENT".equals(((String[]) annotation.values.get(1))[1])) {
                return true;
            }
        }
        return false;
    }
}
