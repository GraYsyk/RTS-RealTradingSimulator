package net.graysenko.RTS.Persistent.Services;

import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
import net.graysenko.RTS.Persistent.Entities.User;
import net.graysenko.RTS.Persistent.Repositories.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor(onConstructor = @__(@Autowired))
public class UserService {

    private final UserRepository userRepository;
    @Transactional(readOnly = true)
    public User findById(Long id) {
        return userRepository.findById(id).orElse(null);
    }
    @Transactional(readOnly = true)
    public User findByEmail(String email) {
        return userRepository.findByEmail(email).orElse(null);
    }

    @Transactional
    public User registerUser(User user) {
        return userRepository.save(user);
    }
}
