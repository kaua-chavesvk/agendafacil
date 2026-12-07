import { Link } from 'react-router-dom';
import { Brand } from '../components/Brand';
import './Inicio.css';

export function Inicio() {
  return (
    <main className="inicio">
      <header>
        <Brand />
        <Link to="/login">Entrar</Link>
      </header>
      <div className="apresentacao">
        <section>
          <h1>Seu próximo horário começa aqui.</h1>
          <p>
            Encontre um profissional, escolha o serviço e reserve um horário
            livre. Se os planos mudarem, reagende em Minhas reservas.
          </p>
          <Link className="comecar" to="/cadastro">
            Criar minha conta <span aria-hidden="true">→</span>
          </Link>
        </section>
        <aside aria-label="Exemplo de agenda">
          <small>AGENDA DE EXEMPLO</small>
          <h2>Quarta-feira, 12 de maio</h2>
          {['Corte de cabelo', 'Horário livre', 'Design de sobrancelhas'].map(
            (item, i) => (
              <div key={item} className={i === 1 ? 'livre' : ''}>
                <strong>{['09:00', '10:00', '11:00'][i]}</strong>
                {item}
              </div>
            ),
          )}
        </aside>
      </div>
      <footer>
        <div>
          <h2>Você atende clientes?</h2>Cadastre seus serviços, defina os dias
          de atendimento e bloqueie horários para pausas.
        </div>
        <Link to="/cadastro?perfil=profissional">
          Cadastrar como profissional →
        </Link>
      </footer>
    </main>
  );
}
